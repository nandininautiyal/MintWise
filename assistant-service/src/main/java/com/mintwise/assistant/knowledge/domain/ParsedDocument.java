package com.mintwise.assistant.knowledge.domain;

import java.util.List;

/**
 * The clean text of one entry of sources.yaml, split into its legal units.
 *
 * @param ref how the document is cited, for example "Section 202"
 * @param headingPath where it sits, for example "Income-tax Act, 2025 > Chapter XIII > Section 202: New tax regime"
 */
public record ParsedDocument(String id, String ref, String headingPath, List<LegalUnit> units) {

	public ParsedDocument {
		units = List.copyOf(units);
	}

}
