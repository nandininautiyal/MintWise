package com.mintwise.assistant.knowledge.domain;

/**
 * One paragraph of a source: a clause such as "(a) wages;", or one row of a table written on one line.
 * The chunker only cuts between paragraphs, unless a single paragraph is too long.
 */
public record Paragraph(Kind kind, String text) {

	public enum Kind {
		TEXT,
		/** A row of an ordinary table. */
		TABLE_ROW,
		/** Tax rates, exemption limits, surcharge, rebate, standard deduction: the amounts to check by eye. */
		RATE_ROW
	}

	public static Paragraph text(String text) {
		return new Paragraph(Kind.TEXT, text);
	}

}
