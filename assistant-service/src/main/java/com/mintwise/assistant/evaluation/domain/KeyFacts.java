package com.mintwise.assistant.evaluation.domain;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/**
 * Looks for a key fact in a source text or an answer. The same amount is written in many ways, so both
 * sides are normalised first:
 * <ul>
 * <li>capitals are ignored, and any run of spaces or line breaks is one space;</li>
 * <li>₹, Rs and Rs. are dropped: "₹ 75000" is "75000";</li>
 * <li>commas inside a number are dropped: "12,00,000" is "1200000";</li>
 * <li>number words up to ninety-nine are digits: "nine months" is "9 months", "twenty-five" is "25";</li>
 * <li>lakh and crore are written out: "12 lakh", "1.5 lakh" and "twelve lakh" are "1200000",
 * "150000" and "1200000";</li>
 * <li>"per cent" and "percent" are "%", without a space in front.</li>
 * </ul>
 * A fact must match as a whole: "5%" is not in "25%", and "50000" is not in "150000". Pure Java, no Spring.
 */
public final class KeyFacts {

	private static final Map<String, Integer> UP_TO_NINETEEN = Map.ofEntries(Map.entry("zero", 0), Map.entry("one", 1),
			Map.entry("two", 2), Map.entry("three", 3), Map.entry("four", 4), Map.entry("five", 5), Map.entry("six", 6),
			Map.entry("seven", 7), Map.entry("eight", 8), Map.entry("nine", 9), Map.entry("ten", 10),
			Map.entry("eleven", 11), Map.entry("twelve", 12), Map.entry("thirteen", 13), Map.entry("fourteen", 14),
			Map.entry("fifteen", 15), Map.entry("sixteen", 16), Map.entry("seventeen", 17), Map.entry("eighteen", 18),
			Map.entry("nineteen", 19));

	private static final Map<String, Integer> TENS = Map.of("twenty", 20, "thirty", 30, "forty", 40, "fifty", 50,
			"sixty", 60, "seventy", 70, "eighty", 80, "ninety", 90);

	/** "forty-five", "forty five" or "forty" (groups 1 and 2), or a word up to "nineteen" (group 3). */
	private static final Pattern NUMBER_WORDS = Pattern.compile("\\b(?:(" + String.join("|", TENS.keySet())
			+ ")(?:[- ](one|two|three|four|five|six|seven|eight|nine))?|(" + String.join("|", UP_TO_NINETEEN.keySet())
			+ "))\\b");

	private static final Pattern CURRENCY = Pattern.compile("₹\\s*|\\brs\\.?\\s*(?=\\d)");

	private static final Pattern COMMA_IN_NUMBER = Pattern.compile("(?<=\\d),(?=\\d)");

	private static final Pattern PERCENT = Pattern.compile("\\s*(?:%|\\bper\\s?cent\\b)");

	private static final Pattern LAKH_OR_CRORE = Pattern.compile("\\b(\\d+(?:\\.\\d+)?)\\s*(lakh|lac|crore)s?\\b");

	private KeyFacts() {
		// static helper only
	}

	public static boolean contains(String text, String fact) {
		// Not inside a longer word or number: no letter, digit or decimal part directly next to it.
		String whole = "(?<![\\p{L}\\d])(?<!\\d\\.)" + Pattern.quote(normalise(fact)) + "(?![\\p{L}\\d])(?!\\.\\d)";
		return Pattern.compile(whole).matcher(normalise(text)).find();
	}

	static String normalise(String text) {
		String result = text.toLowerCase(Locale.ROOT).replaceAll("[\\s\\u00a0]+", " ").strip();
		result = CURRENCY.matcher(result).replaceAll("");
		result = COMMA_IN_NUMBER.matcher(result).replaceAll("");
		result = NUMBER_WORDS.matcher(result).replaceAll(KeyFacts::inDigits);
		result = PERCENT.matcher(result).replaceAll("%");
		return LAKH_OR_CRORE.matcher(result).replaceAll(KeyFacts::writtenOut);
	}

	private static String inDigits(MatchResult words) {
		if (words.group(3) != null) {
			return String.valueOf(UP_TO_NINETEEN.get(words.group(3)));
		}
		int ones = (words.group(2) != null) ? UP_TO_NINETEEN.get(words.group(2)) : 0;
		return String.valueOf(TENS.get(words.group(1)) + ones);
	}

	private static String writtenOut(MatchResult amount) {
		BigDecimal unit = amount.group(2).equals("crore") ? new BigDecimal(10_000_000) : new BigDecimal(100_000);
		return new BigDecimal(amount.group(1)).multiply(unit).stripTrailingZeros().toPlainString();
	}

}
