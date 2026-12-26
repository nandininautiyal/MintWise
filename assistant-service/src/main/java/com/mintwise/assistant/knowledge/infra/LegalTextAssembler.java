package com.mintwise.assistant.knowledge.infra;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mintwise.assistant.knowledge.domain.LegalUnit;
import com.mintwise.assistant.knowledge.domain.Paragraph;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.Entry;
import com.mintwise.assistant.knowledge.infra.CorpusProperties.EntryType;

/**
 * Turns the printed lines of one entry into legal units. It goes through the lines once: a line opens
 * a new unit, belongs to a table, opens a new paragraph (clause), or continues the current paragraph.
 */
class LegalTextAssembler {

	/** The line of column letters under a table header: "A B C" or "(A) (B) (C)". It repeats on every page. */
	private static final Pattern COLUMN_LETTERS = Pattern.compile("A B( C( D( E)?)?)?|\\(A\\) \\(B\\)( \\(C\\)( \\(D\\))?)?");

	private static final Pattern TABLE_TITLE = Pattern.compile("TABLE( \\d+)?");

	private static final Pattern HEADER_START = Pattern.compile("Sl\\.( No\\.)?( .*)?");

	/** A header has at most this many lines above its column letters. */
	private static final int MAX_HEADER_LINES = 9;

	/** The Finance Act's slab tables have this title and two columns without letters. */
	private static final Pattern RATES_TITLE = Pattern.compile("Rates of income-tax");

	private static final Pattern RATE_PARAGRAPH = Pattern.compile("Paragraph [A-F]");

	private static final Pattern NUMBERED_ROW = Pattern.compile("^\\d+\\.?([A-Z]\\.?)?\\s*$");

	private static final Pattern BRACKET_ROW = Pattern.compile("^\\(\\d+\\)");

	/** "(4) or (5) for the said tax year" at the start of a line is the rest of a cross-reference. */
	private static final String NOT_A_REFERENCE = "(?! ?(,|or|and|to) ?\\()";

	/** A clause. The Act puts "[" in front of text that was inserted later. */
	private static final Pattern CLAUSE = Pattern
		.compile("(\\[?\\([a-zA-Z0-9]{1,5}\\)" + NOT_A_REFERENCE + "|•|[a-z]\\)|\\d+[.)] ).*");

	private static final Pattern FAQ_PART = Pattern.compile("Ans[:.].*|Relevant Content.*|Example.*|Illustration.*|Note.*");

	/** After one of these, or after "and" / "or", a line that starts with "(a)" is really a new clause. */
	private static final Pattern PARAGRAPH_END = Pattern.compile("(?s).*([.;:,?—–]|\\band|\\bor|\\])");

	private final Entry entry;

	private final List<LegalUnit> units = new ArrayList<>();

	private String label = "";

	/** Number of the last "(1)" or "1." that opened a unit; the next unit must have the next number. */
	private int unitNumber;

	private String paragraphLetter = "";

	private List<Paragraph> paragraphs = new ArrayList<>();

	private final StringBuilder paragraph = new StringBuilder();

	private float paragraphX;

	private String heading = "";

	private TableReader table;

	private int tablePage;

	/** Header lines of a table whose line of column letters hasn't come yet; null: not in a header. */
	private List<TextLine> tableHeader;

	LegalTextAssembler(Entry entry) {
		this.entry = entry;
	}

	List<LegalUnit> assemble(List<TextLine> lines) {
		for (int i = 0; i < lines.size(); i++) {
			TextLine line = lines.get(i);
			String text = TextCleaner.clean(line.text());
			boolean headerFollows = tableHeader == null && startsTableHeader(lines, i);
			if (!text.matches("\\*+") && !readTable(line, text, headerFollows)) {
				readText(line, text);
			}
		}
		endTable();
		endUnit();
		return units;
	}

	// ---- Tables ----

	/** "TABLE" or "Sl. No." can also be part of a sentence; only a header is followed by column letters. */
	private static boolean startsTableHeader(List<TextLine> lines, int index) {
		String text = TextCleaner.clean(lines.get(index).text());
		return (TABLE_TITLE.matcher(text).matches() || HEADER_START.matcher(text).matches())
				&& lines.subList(index + 1, Math.min(lines.size(), index + 1 + MAX_HEADER_LINES))
					.stream()
					.anyMatch(line -> COLUMN_LETTERS.matcher(TextCleaner.clean(line.text())).matches());
	}

	/** @return true if the line was part of a table */
	private boolean readTable(TextLine line, String text, boolean headerFollows) {
		if (tableHeader != null && COLUMN_LETTERS.matcher(text).matches()) {
			startOrContinueTable(line);
			return true;
		}
		if (tableHeader != null) {
			tableHeader.add(line);
			return true;
		}
		if (COLUMN_LETTERS.matcher(text).matches() && table != null) {
			tableHeader = new ArrayList<>();
			startOrContinueTable(line);
			return true;
		}
		if (headerFollows) {
			tableHeader = new ArrayList<>();
			if (!TABLE_TITLE.matcher(text).matches()) {
				tableHeader.add(line);
			}
			else {
				endTable();
			}
			return true;
		}
		if (entry.type() == EntryType.RATE_SCHEDULE && RATES_TITLE.matcher(text).matches()) {
			endTable();
			endParagraph();
			// Text runs from about 123 to 477 points; one column in each half.
			table = new TableReader(List.of(210f, 390f), BRACKET_ROW, 126f, List.of("Total income", "Rate of income-tax"));
			tablePage = line.page();
			return true;
		}
		boolean sideHeading = entry.type() == EntryType.SCHEDULE && line.allBold();
		if (table != null && (RATE_PARAGRAPH.matcher(text).matches() || nextSubSection(text) != null || sideHeading)) {
			endTable();
			return false;
		}
		if (table != null) {
			if (line.page() != tablePage) {
				table.endPage();
				tablePage = line.page();
			}
			if (table.add(line)) {
				return true;
			}
			endTable();
		}
		return false;
	}

	private void startOrContinueTable(TextLine letters) {
		List<Float> middles = letters.words().stream().map(word -> (word.x() + word.endX()) / 2).toList();
		if (table != null && table.columns() == middles.size()) {
			// The same table on the next page: the header is only a repetition.
			table.endPage();
		}
		else {
			endTable();
			endParagraph();
			List<TextLine> header = tableHeader;
			float left = (float) header.stream().mapToDouble(TextLine::x).min().orElse(letters.x());
			table = new TableReader(middles, header, NUMBERED_ROW, left - 6);
		}
		tablePage = letters.page();
		tableHeader = null;
	}

	private void endTable() {
		if (table == null) {
			return;
		}
		table.endPage();
		if (entry.type() == EntryType.SCHEDULE_ROWS) {
			endUnit();
			for (String row : entry.keep()) {
				List<Paragraph> kept = table.paragraphs(List.of(row));
				if (!kept.isEmpty()) {
					units.add(new LegalUnit("Sl. No. " + row, kept, entry.lawTag(row)));
				}
			}
		}
		else {
			List<Paragraph> kept = table.paragraphs(rowsToKeep());
			if (kept.isEmpty()) {
				throw new CorpusException(entry.id() + " " + label + ": the table has no row " + rowsToKeep());
			}
			paragraphs.addAll(kept);
		}
		table = null;
	}

	private List<String> rowsToKeep() {
		return entry.keepRows()
			.stream()
			.filter(filter -> filter.unit().equals(CorpusReview.plain(label)))
			.findFirst()
			.map(CorpusProperties.RowFilter::rows)
			.orElse(List.of());
	}

	// ---- Text ----

	private void readText(TextLine line, String text) {
		if (entry.type() == EntryType.SCHEDULE && line.allBold()
				|| entry.type() == EntryType.FAQ && line.allBold() && isFaqHeading(text)) {
			// A side heading such as "Payment on insurance policy." introduces the next unit.
			endParagraph();
			heading = heading.isEmpty() ? text : heading + " " + text;
			return;
		}
		String newLabel = labelOfNewUnit(line, text);
		if (newLabel != null) {
			endUnit();
			label = newLabel;
			if (!heading.isEmpty()) {
				paragraphs.add(Paragraph.text(heading));
				heading = "";
			}
		}
		else if (startsNewParagraph(line, text)) {
			endParagraph();
		}
		if (paragraph.isEmpty()) {
			paragraphX = line.x();
		}
		TextCleaner.join(paragraph, text);
	}

	/** "TOPIC 3: ..." or "B. ...", or the second line of such a heading. */
	private boolean isFaqHeading(String text) {
		return text.matches("(TOPIC \\d+:|[A-Z]\\.) .*") || !heading.isEmpty() && !text.matches("Q ?\\d.*");
	}

	private String labelOfNewUnit(TextLine line, String text) {
		return switch (entry.type()) {
			case SECTION -> {
				String number = nextSubSection(text);
				if (number != null) {
					unitNumber++;
				}
				yield number;
			}
			case SCHEDULE -> isNextNumber(firstGroup("^(\\d+)\\. ", text)) ? "paragraph " + ++unitNumber : null;
			case FAQ -> {
				String question = line.words().getFirst().bold() ? firstGroup("^Q ?(\\d+(\\.\\d+)?)", text) : null;
				yield question != null ? "Q" + question : null;
			}
			case RATE_SCHEDULE -> {
				String letter = firstGroup("^Paragraph ([A-F])$", text);
				if (letter != null) {
					paragraphLetter = "Paragraph " + letter;
					yield paragraphLetter;
				}
				String roman = firstGroup("^(\\(I{1,3}\\)) In the case", text);
				yield roman == null ? null : paragraphLetter + roman;
			}
			case SCHEDULE_ROWS, HTML_RULE -> null;
		};
	}

	/** @return "(3)" if the line opens sub-section 3 and the last one was 2; otherwise null */
	private String nextSubSection(String text) {
		if (entry.type() != EntryType.SECTION) {
			return null;
		}
		String number = firstGroup("^\\[?\\((\\d+)\\)" + NOT_A_REFERENCE, text);
		return isNextNumber(number) ? "(" + number + ")" : null;
	}

	private boolean isNextNumber(String number) {
		return number != null && isParagraphEnd() && Integer.parseInt(number) == unitNumber + 1;
	}

	private boolean startsNewParagraph(TextLine line, String text) {
		if (entry.type() == EntryType.FAQ && FAQ_PART.matcher(text).matches()) {
			return true;
		}
		// "... referred to in section 45(3)" + "(a);" is one sentence, so the line before must have ended.
		boolean backToTheLeft = line.x() < paragraphX - 10;
		return isParagraphEnd() && (CLAUSE.matcher(text).matches() || backToTheLeft && entry.type() != EntryType.FAQ
				&& paragraph.toString().matches("(?s).*[.;:,—–]"));
	}

	private boolean isParagraphEnd() {
		return paragraph.isEmpty() || PARAGRAPH_END.matcher(paragraph).matches();
	}

	private void endParagraph() {
		if (!paragraph.isEmpty()) {
			paragraphs.add(Paragraph.text(paragraph.toString()));
			paragraph.setLength(0);
		}
	}

	private void endUnit() {
		endParagraph();
		if (!paragraphs.isEmpty()) {
			units.add(new LegalUnit(label, paragraphs, entry.lawTag(CorpusReview.plain(label))));
			paragraphs = new ArrayList<>();
		}
		label = "";
	}

	private static String firstGroup(String regex, String text) {
		Matcher matcher = Pattern.compile(regex).matcher(text);
		return matcher.find() ? matcher.group(1) : null;
	}

}
