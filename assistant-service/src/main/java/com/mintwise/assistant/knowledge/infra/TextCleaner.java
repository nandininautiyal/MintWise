package com.mintwise.assistant.knowledge.infra;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small repairs of text that came out of a PDF. */
final class TextCleaner {

	/** A word cut at the end of a line: "notifi-" + "cation". */
	private static final Pattern CUT_WORD = Pattern.compile("(\\p{L}+)-$");

	/**
	 * In these words the hyphen belongs there ("sub-section", "income-tax"), so it stays. The whole word
	 * decides, because "sub-" also occurs in "sub-scription", which is only cut.
	 */
	private static final Pattern REAL_HYPHEN = Pattern.compile("(?i)(sub-(section|clause|paragraph|rule|item)"
			+ "|co-(op|own)|(non|self|income|unit|debenture|long|short|half)-|check-up|set-(off|up)|one-|para-military"
			+ "|start-up|show-cause|carry-forward|lock-in|in-default|block-period|(vis|a)-(a-)?vis|pre-(paid|construction)|e-(filing|verif)|medi-?claim|by-law|profit-sharing).*");

	private TextCleaner() {
		// static helper only
	}

	/** Adds the next printed line to {@code text}, putting a word that was cut in two back together. */
	static void join(StringBuilder text, String nextLine) {
		if (nextLine.isEmpty()) {
			return;
		}
		if (text.isEmpty()) {
			text.append(clean(nextLine));
			return;
		}
		Matcher cut = CUT_WORD.matcher(text);
		if (cut.find() && Character.isLetter(nextLine.charAt(0))) {
			boolean onlyCut = Character.isLowerCase(nextLine.charAt(0))
					&& !REAL_HYPHEN.matcher(cut.group() + nextLine).matches();
			if (onlyCut) {
				text.setLength(text.length() - 1);
			}
		}
		else if (!text.toString().matches("(?s).*\\d-") || !Character.isDigit(nextLine.charAt(0))) {
			text.append(' ');
		}
		text.append(clean(nextLine));
	}

	/** The Act's font stores the rupee sign as a backtick, sometimes as an accent (U+0300). */
	static String clean(String line) {
		return line.replaceAll("[`\\u0300]\\s*", "₹ ").replace('\u00a0', ' ').replaceAll(" {2,}", " ").strip();
	}

}
