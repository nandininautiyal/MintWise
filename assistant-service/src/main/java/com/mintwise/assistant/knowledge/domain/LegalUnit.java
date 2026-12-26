package com.mintwise.assistant.knowledge.domain;

import java.util.List;

/**
 * The part of a document that normally becomes one chunk: a sub-section, a schedule paragraph or a
 * question with its answer.
 *
 * @param label what identifies it inside its document, for example "(1)"; empty if the section has
 *        no sub-sections
 */
public record LegalUnit(String label, List<Paragraph> paragraphs, LawTag lawTag) {

	public LegalUnit {
		paragraphs = List.copyOf(paragraphs);
	}

	public LegalUnit withParagraphs(List<Paragraph> newParagraphs) {
		return new LegalUnit(label, newParagraphs, lawTag);
	}

}
