package com.mintwise.assistant.retrieval.domain;

/** Which words of a question a chunk must contain to be found by keyword search. */
public enum KeywordMatching {

	/** At least one; chunks with more of them, closer together, rank higher. Used for answering. */
	ANY_WORD,

	/**
	 * Every one, which is what websearch_to_tsquery does with plain text. Only the evaluation uses it, as a
	 * comparison: a whole question almost never has all its words in one chunk.
	 */
	ALL_WORDS

}
