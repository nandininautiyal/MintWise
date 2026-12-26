package com.mintwise.assistant.knowledge.infra;

import java.util.List;
import java.util.stream.Collectors;

/**
 * One printed line of a PDF page, with the position of every word.
 *
 * @param page page number, from 1
 */
record TextLine(int page, List<Word> words) {

	/** @param x left edge, in points; {@code endX} the right edge */
	record Word(String text, float x, float endX, boolean bold) {
	}

	String text() {
		return words.stream().map(Word::text).collect(Collectors.joining(" "));
	}

	float x() {
		return words.getFirst().x();
	}

	boolean allBold() {
		return words.stream().allMatch(Word::bold);
	}

}
