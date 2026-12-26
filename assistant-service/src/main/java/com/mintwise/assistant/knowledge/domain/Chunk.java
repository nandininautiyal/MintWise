package com.mintwise.assistant.knowledge.domain;

/**
 * A piece of a source that is searched and cited as a whole.
 *
 * @param ordinal position inside its document, from 0
 * @param sectionRef what a citation shows, for example "Section 202(1)" or "Section 202(3) to (5)"
 * @param headingPath the document's heading path plus the units in this chunk
 * @param tokenCount estimated tokens of {@link #textToEmbed()} (see {@link TokenEstimator})
 * @param rateTable true if it contains rates or limits to check by eye
 * @param lawTag the law and tax year of every unit in this chunk
 */
public record Chunk(String documentId, int ordinal, String sectionRef, String headingPath, String body, int tokenCount,
		boolean rateTable, LawTag lawTag) {

	/** The heading path goes in front, so a bare "(b) ..." still says which section it belongs to. */
	public String textToEmbed() {
		return headingPath + "\n" + body;
	}

}
