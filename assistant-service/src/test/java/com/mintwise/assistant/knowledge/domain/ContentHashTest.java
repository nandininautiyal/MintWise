package com.mintwise.assistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.mintwise.assistant.knowledge.domain.LawTag.Law;
import org.junit.jupiter.api.Test;

class ContentHashTest {

	private static final LawTag TAG = new LawTag(Law.ITA_2025, "2026-27");

	private static final String HASH = hash("Section 1", "Act > Section 1", "Text.", TAG);

	@Test
	void theSameChunksGiveTheSameHash() {
		assertThat(hash("Section 1", "Act > Section 1", "Text.", TAG)).isEqualTo(HASH).hasSize(64);
	}

	@Test
	void everyStoredPartCounts() {
		assertThat(hash("Section 2", "Act > Section 1", "Text.", TAG)).isNotEqualTo(HASH);
		assertThat(hash("Section 1", "Act > Section 2", "Text.", TAG)).isNotEqualTo(HASH);
		assertThat(hash("Section 1", "Act > Section 1", "Other.", TAG)).isNotEqualTo(HASH);
		assertThat(hash("Section 1", "Act > Section 1", "Text.", new LawTag(Law.ITA_1961, "2026-27"))).isNotEqualTo(HASH);
		assertThat(hash("Section 1", "Act > Section 1", "Text.", new LawTag(Law.ITA_2025, null))).isNotEqualTo(HASH);
	}

	@Test
	void textThatMovesFromOnePartToTheNextIsAChange() {
		assertThat(hash("ab", "c", "Text.", TAG)).isNotEqualTo(hash("a", "bc", "Text.", TAG));
	}

	private static String hash(String sectionRef, String headingPath, String body, LawTag tag) {
		return ContentHash.of(List.of(new Chunk("D1", 0, sectionRef, headingPath, body, 10, false, tag)));
	}

}
