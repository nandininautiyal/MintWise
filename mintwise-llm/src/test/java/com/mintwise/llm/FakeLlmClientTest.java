package com.mintwise.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;

import org.junit.jupiter.api.Test;

class FakeLlmClientTest {

	private final FakeLlmClient fake = new FakeLlmClient();

	@Test
	void vectorsHave1024NumbersAndLengthOne() {
		float[] vector = fake.embedQuery("standard deduction");

		assertThat(vector).hasSize(1024);
		assertThat(length(vector)).isCloseTo(1.0, within(1e-5));
	}

	@Test
	void sameTextGivesTheSameVectorEveryTime() {
		assertThat(fake.embedQuery("section 87A")).containsExactly(new FakeLlmClient().embedQuery("section 87A"));
		// A query and a document with the same text match too: the fake adds no prefix.
		assertThat(fake.embedDocuments(List.of("section 87A")).getFirst()).containsExactly(fake.embedQuery("section 87A"));
	}

	@Test
	void vectorIsTheSameOnEveryMachine() {
		// Fixed numbers: if these change, every stored test vector changes with them.
		float[] vector = fake.embedQuery("section 87A");
		float[] firstThree = { vector[0], vector[1], vector[2] };

		assertThat(firstThree).containsExactly(FIRST_THREE_OF_SECTION_87A);
	}

	@Test
	void differentTextsGiveDifferentVectors() {
		List<float[]> vectors = fake.embedDocuments(List.of("old regime", "new regime"));

		assertThat(vectors.get(0)).isNotEqualTo(vectors.get(1));
		// Unrelated random vectors in 1024 dimensions are nearly at right angles (cosine near 0).
		assertThat(dot(vectors.get(0), vectors.get(1))).isBetween(-0.2, 0.2);
	}

	@Test
	void chatAndStreamGiveTheFixedReply() {
		ChatPrompt prompt = new ChatPrompt("system", "user");

		assertThat(fake.chat(prompt)).isEqualTo(FakeLlmClient.REPLY);
		assertThat(String.join("", fake.streamChat(prompt).collectList().block())).isEqualTo(FakeLlmClient.REPLY);
		assertThat(fake.streamChat(prompt).count().block()).isGreaterThan(1L);
	}

	/** Computed once with the same algorithm in jshell; see vectorIsTheSameOnEveryMachine. */
	private static final float[] FIRST_THREE_OF_SECTION_87A = { 0.03518847f, 0.051725533f, 0.022732023f };

	private static double length(float[] v) {
		return Math.sqrt(dot(v, v));
	}

	private static double dot(float[] a, float[] b) {
		double sum = 0;
		for (int i = 0; i < a.length; i++) {
			sum += (double) a[i] * b[i];
		}
		return sum;
	}

}
