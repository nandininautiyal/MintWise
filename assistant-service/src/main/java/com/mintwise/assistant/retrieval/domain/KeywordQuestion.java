package com.mintwise.assistant.retrieval.domain;

import java.util.List;
import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Reads what keyword search needs from a question. Pure Java, no Spring. */
public final class KeywordQuestion {

	/** A decimal number such as 11.5, or a run of letters and digits. \p{M}: vowel signs in Hindi script. */
	private static final Pattern WORD = Pattern.compile("\\p{N}+\\.\\p{N}+|[\\p{L}\\p{M}\\p{N}]+");

	/** "section 202", "sections 202(1)", "sec. 80C", "u/s 87A": the number and its letters are group 1. */
	private static final Pattern SECTION = Pattern.compile("\\b(?:sections?|sec\\.?|u/s\\.?)\\s*(\\d+[a-z]{0,3})\\b",
			Pattern.CASE_INSENSITIVE);

	private KeywordQuestion() {
		// static helper only
	}

	/**
	 * The question's words with "or" between them, which websearch_to_tsquery reads as "any of these".
	 * Punctuation is dropped, because a minus or a quote would be an instruction to websearch_to_tsquery.
	 * The question's own "or" is dropped too, so there are never two in a row.
	 */
	public static String anyWord(String question) {
		return WORD.matcher(question)
			.results()
			.map(MatchResult::group)
			.filter(word -> !word.equalsIgnoreCase("or"))
			.collect(Collectors.joining(" or "));
	}

	/** The sections the question names, written as in chunks.section_ref without the sub-section: "Section 202". */
	public static List<String> namedSections(String question) {
		return SECTION.matcher(question)
			.results()
			.map(match -> "Section " + match.group(1).toUpperCase(Locale.ROOT))
			.distinct()
			.toList();
	}

}
