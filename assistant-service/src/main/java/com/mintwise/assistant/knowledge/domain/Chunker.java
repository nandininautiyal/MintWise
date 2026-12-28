package com.mintwise.assistant.knowledge.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Cuts a parsed document into chunks. Pure Java: no Spring, no files, no model.
 * <ol>
 * <li>Each legal unit (sub-section) is one piece.</li>
 * <li>A piece above the maximum size is split between its paragraphs (clauses or table rows), into
 * parts of similar size. A single paragraph that is too long is split between sentences.</li>
 * <li>A piece below the minimum size is merged with its neighbour, if the two fit together and are
 * about the same law and tax year.</li>
 * </ol>
 * Pieces of different documents are never merged, so a chunk always cites one section. A section that
 * is short as a whole therefore stays a short chunk. A single sentence or table row above the maximum also
 * stays whole.
 */
public final class Chunker {

	/**
	 * The space after a full stop, semicolon or question mark. Not after "Sl." or "No.", and "; or" stays
	 * with the clause before it.
	 */
	private static final Pattern SENTENCE_END = Pattern
		.compile("(?<=[.;?]|; or|; and)(?<!\\b(Sl|No|Nos|Rs|Mr|Mrs|vs)\\.) +(?!or\\b|and\\b|\\|)");

	/** A label with its last number apart: "(2)" is "(", 2, ")" and "Q1.12" is "Q1.", 12, "". */
	private static final Pattern NUMBERED_LABEL = Pattern.compile("(.*?)(\\d+)(\\D*)");

	/** One or more neighbouring units, or a part of one unit. */
	private record Piece(List<String> unitLabels, List<Paragraph> paragraphs, LawTag lawTag) {

		int tokens() {
			return tokensOf(paragraphs);
		}

		Piece mergedWith(Piece next) {
			List<Paragraph> all = new ArrayList<>(paragraphs);
			all.addAll(next.paragraphs);
			// Two parts of one unit have the same label; text before the first unit has none.
			List<String> labels = Stream.concat(unitLabels.stream(), next.unitLabels.stream())
				.filter(label -> !label.isEmpty())
				.distinct()
				.toList();
			return new Piece(labels, all, lawTag);
		}

	}

	private final int minTokens;

	private final int maxTokens;

	/** Sizes in estimated tokens (see {@link TokenEstimator}), including the heading path. */
	public Chunker(int minTokens, int maxTokens) {
		if (minTokens < 1 || minTokens >= maxTokens) {
			throw new IllegalArgumentException(
					"The minimum chunk size must be at least 1 and below the maximum, but they are " + minTokens + " and " + maxTokens);
		}
		this.minTokens = minTokens;
		this.maxTokens = maxTokens;
	}

	public int minTokens() {
		return minTokens;
	}

	public int maxTokens() {
		return maxTokens;
	}

	public List<Chunk> chunk(ParsedDocument document) {
		// The heading path is embedded with every chunk, so it uses up part of the budget.
		int longestLabel = document.units().stream().mapToInt(unit -> TokenEstimator.estimate(unit.label())).max().orElse(0);
		int labelTokens = 2 * longestLabel + 2;
		int headingTokens = TokenEstimator.estimate(document.headingPath()) + labelTokens;
		int maxBody = maxTokens - headingTokens;
		int minBody = minTokens - headingTokens;

		List<Piece> pieces = new ArrayList<>();
		for (LegalUnit unit : document.units()) {
			pieces.addAll(split(unit, maxBody));
		}
		List<Chunk> chunks = new ArrayList<>();
		for (Piece piece : mergeSmall(pieces, minBody, maxBody, labelTokens)) {
			chunks.add(toChunk(document, chunks.size(), piece));
		}
		return chunks;
	}

	private static List<Piece> split(LegalUnit unit, int maxBody) {
		int total = tokensOf(unit.paragraphs());
		if (total <= maxBody) {
			return List.of(new Piece(List.of(unit.label()), unit.paragraphs(), unit.lawTag()));
		}
		List<Paragraph> paragraphs = new ArrayList<>();
		for (Paragraph paragraph : unit.paragraphs()) {
			paragraphs.addAll(splitLongParagraph(paragraph, maxBody));
		}
		// Aim for parts of equal size, so the last part isn't a tiny leftover.
		int parts = Math.ceilDiv(total, maxBody);
		int target = Math.ceilDiv(total, parts);

		List<Piece> pieces = new ArrayList<>();
		List<Paragraph> current = new ArrayList<>();
		for (Paragraph next : paragraphs) {
			int currentTokens = tokensOf(current);
			boolean full = currentTokens >= target || currentTokens + tokensOf(List.of(next)) > maxBody;
			if (!current.isEmpty() && full) {
				List<Paragraph> carried = removeTrailingLeadIn(current);
				pieces.add(new Piece(List.of(unit.label()), current, unit.lawTag()));
				current = new ArrayList<>(carried);
				if (tokensOf(current) + tokensOf(List.of(next)) > maxBody) {
					pieces.add(new Piece(List.of(unit.label()), current, unit.lawTag()));
					current = new ArrayList<>();
				}
			}
			current.add(next);
		}
		pieces.add(new Piece(List.of(unit.label()), current, unit.lawTag()));
		return pieces;
	}

	/** A line such as "without any deduction under—" belongs with the clauses that follow it. */
	private static List<Paragraph> removeTrailingLeadIn(List<Paragraph> paragraphs) {
		if (paragraphs.size() > 1 && paragraphs.getLast().text().matches("(?s).*[—–:]")) {
			return List.of(paragraphs.removeLast());
		}
		return List.of();
	}

	private static List<Paragraph> splitLongParagraph(Paragraph paragraph, int maxBody) {
		if (TokenEstimator.estimate(paragraph.text()) <= maxBody) {
			return List.of(paragraph);
		}
		return SENTENCE_END.splitAsStream(paragraph.text())
			.map(sentence -> new Paragraph(paragraph.kind(), sentence))
			.toList();
	}

	private static List<Piece> mergeSmall(List<Piece> pieces, int minBody, int maxBody, int labelTokens) {
		List<Piece> merged = new ArrayList<>();
		for (Piece next : pieces) {
			if (!merged.isEmpty()) {
				Piece previous = merged.getLast();
				boolean oneIsSmall = previous.tokens() < minBody || next.tokens() < minBody;
				Piece both = previous.mergedWith(next);
				// A list of labels can be longer than the two labels that maxBody leaves room for.
				int extraLabelTokens = Math.max(0, TokenEstimator.estimate(labels(both)) - labelTokens);
				boolean sameLaw = previous.lawTag().equals(next.lawTag());
				if (oneIsSmall && sameLaw && both.tokens() + extraLabelTokens <= maxBody) {
					merged.set(merged.size() - 1, both);
					continue;
				}
			}
			merged.add(next);
		}
		return merged;
	}

	private static Chunk toChunk(ParsedDocument document, int ordinal, Piece piece) {
		String labels = labels(piece);
		// "(1)" belongs directly behind "Section 202"; a word such as "Q1.9" or "paragraph 2" needs a comma.
		String separator = labels.isEmpty() || labels.startsWith("(") ? "" : ", ";
		String headingPath = labels.isEmpty() ? document.headingPath() : document.headingPath() + " > " + labels;
		String body = String.join("\n", piece.paragraphs().stream().map(Paragraph::text).toList());
		boolean rateTable = piece.paragraphs().stream().anyMatch(p -> p.kind() == Paragraph.Kind.RATE_ROW);
		int tokens = TokenEstimator.estimate(headingPath) + TokenEstimator.estimate(body);
		return new Chunk(document.id(), ordinal, document.ref() + separator + labels, headingPath, body, tokens, rateTable,
				piece.lawTag());
	}

	/** "(1) to (3)", but "Q1.2, Q1.7" if units between them were left out: a citation must not claim those. */
	private static String labels(Piece piece) {
		List<String> labels = piece.unitLabels();
		for (int i = 1; i < labels.size(); i++) {
			if (!isNext(labels.get(i - 1), labels.get(i))) {
				return String.join(", ", labels);
			}
		}
		return labels.size() > 1 ? labels.getFirst() + " to " + labels.getLast() : String.join("", labels);
	}

	private static boolean isNext(String label, String next) {
		Matcher a = NUMBERED_LABEL.matcher(label);
		Matcher b = NUMBERED_LABEL.matcher(next);
		return a.matches() && b.matches() && a.group(1).equals(b.group(1)) && a.group(3).equals(b.group(3))
				&& Integer.parseInt(b.group(2)) == Integer.parseInt(a.group(2)) + 1;
	}

	private static int tokensOf(List<Paragraph> paragraphs) {
		return paragraphs.stream().mapToInt(paragraph -> TokenEstimator.estimate(paragraph.text())).sum();
	}

}
