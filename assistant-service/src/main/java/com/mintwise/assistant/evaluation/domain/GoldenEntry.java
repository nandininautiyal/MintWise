package com.mintwise.assistant.evaluation.domain;

import java.util.List;

/**
 * One question of eval/golden.yaml and what the assistant should do with it. The comment at the top of
 * that file explains the fields.
 *
 * @param kind null while the entry is not finished
 * @param expected the places that answer the question; any one of them is enough
 * @param mustMentionRegime the regime a right answer has to name, because the deduction depends on it; null
 * if it doesn't. A7 scores it apart from the key facts.
 */
public record GoldenEntry(String id, String question, Kind kind, List<Place> expected, List<KeyFact> keyFacts,
		Regime mustMentionRegime, Route expectedRoute, String why, boolean verified) {

	public enum Kind {
		ANSWERABLE, UNANSWERABLE, OUT_OF_SCOPE
	}

	public enum Regime {
		OLD, NEW
	}

	/** The fixed replies of LLD Section 9. */
	public enum Route {
		PRODUCT_PICK, OTHER_REGULATOR, EARLIER_TAX_YEAR
	}

	/**
	 * @param entry an entry id from sources.yaml, stored as documents.entry_key
	 * @param unit the part of it, for example "1" or "Q8.10"; null for the whole entry
	 */
	public record Place(String entry, String unit) {

		public boolean covers(String entryKey, String sectionRef) {
			return entry.equals(entryKey) && (unit == null || SectionUnits.covers(sectionRef, unit));
		}

	}

	public GoldenEntry {
		question = (question != null) ? question : "";
		expected = (expected != null) ? List.copyOf(expected) : List.of();
		keyFacts = (keyFacts != null) ? List.copyOf(keyFacts) : List.of();
	}

	public boolean isFinished() {
		return kind != null;
	}

	/**
	 * Is this chunk a right search result? It must be from an expected place and contain a key fact. The
	 * second part matters when a long unit was split into several chunks and only one has the answer.
	 */
	public boolean isAnsweredBy(String entryKey, String sectionRef, String body) {
		return expected.stream().anyMatch(place -> place.covers(entryKey, sectionRef))
				&& keyFacts.stream().anyMatch(fact -> fact.isIn(body));
	}

}
