package com.mintwise.assistant.evaluation.domain;

import java.util.List;

/**
 * One fact a right answer must state. Some facts have more than one correct wording ("nine months" from
 * the end of the year is also "31 December"), so any one of the alternatives is enough.
 *
 * @param anyOf the correct wordings, usually just one
 */
public record KeyFact(List<String> anyOf) {

	public KeyFact {
		anyOf = (anyOf != null) ? List.copyOf(anyOf) : List.of();
		// A blank wording would be found in every text.
		if (anyOf.isEmpty() || anyOf.stream().anyMatch(String::isBlank)) {
			throw new IllegalArgumentException("A key fact needs at least one wording, and none may be blank");
		}
	}

	/**
	 * For a fact with one wording. Spring's Binder also finds this method by its name and uses it to turn
	 * a plain string in golden.yaml into a KeyFact.
	 */
	public static KeyFact of(String wording) {
		return new KeyFact(List.of(wording));
	}

	public boolean isIn(String text) {
		return anyOf.stream().anyMatch(wording -> KeyFacts.contains(text, wording));
	}

	@Override
	public String toString() {
		return String.join(" / ", anyOf);
	}

}
