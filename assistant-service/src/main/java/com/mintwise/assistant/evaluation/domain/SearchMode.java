package com.mintwise.assistant.evaluation.domain;

/** The ways of searching that the evaluation compares. */
public enum SearchMode {

	VECTOR("Vector only"),
	KEYWORD_ANY_WORD("Keyword only (any word)"),
	KEYWORD_ALL_WORDS("Keyword only (all words)"),
	HYBRID_ANY_WORD("**Hybrid (any word), used by the app**"),
	HYBRID_ALL_WORDS("Hybrid (all words)");

	private final String label;

	SearchMode(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
