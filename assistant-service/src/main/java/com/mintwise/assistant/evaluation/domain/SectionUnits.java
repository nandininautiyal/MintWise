package com.mintwise.assistant.evaluation.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads which units a chunk's section reference covers: "Section 202(2) to (3)" covers units 2 and 3,
 * "Transition FAQs, Q1.2, Q1.7" covers Q1.2 and Q1.7 but not Q1.5. Pure Java, no Spring.
 */
final class SectionUnits {

	/** What stands around a number in a reference: "Section 202(1)", "(3)", "Sl. No. 11", "paragraph 1". */
	private static final Pattern NUMBERED = Pattern.compile("(?:.*\\(|Sl\\. No\\. |.*paragraph )(\\d+)\\)?");

	private static final Pattern PREFIX_AND_NUMBER = Pattern.compile("(.*?)(\\d+)");

	private SectionUnits() {
		// static helper only
	}

	static boolean covers(String sectionRef, String unit) {
		for (String part : sectionRef.split(", ")) {
			String[] range = part.split(" to ");
			String first = unitOf(range[0]);
			if (range.length == 1 ? first.equals(unit) : isBetween(unit, first, unitOf(range[1]))) {
				return true;
			}
		}
		return false;
	}

	private static String unitOf(String part) {
		Matcher numbered = NUMBERED.matcher(part);
		return numbered.matches() ? numbered.group(1) : part;
	}

	/** Q3.9 is between Q3.8 and Q3.10: same text in front, and the last number is in the range. */
	private static boolean isBetween(String unit, String first, String last) {
		Matcher u = PREFIX_AND_NUMBER.matcher(unit);
		Matcher f = PREFIX_AND_NUMBER.matcher(first);
		Matcher l = PREFIX_AND_NUMBER.matcher(last);
		if (!u.matches() || !f.matches() || !l.matches()) {
			return false;
		}
		int number = Integer.parseInt(u.group(2));
		return u.group(1).equals(f.group(1)) && u.group(1).equals(l.group(1))
				&& number >= Integer.parseInt(f.group(2)) && number <= Integer.parseInt(l.group(2));
	}

}
