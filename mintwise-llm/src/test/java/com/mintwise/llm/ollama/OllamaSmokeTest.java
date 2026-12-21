package com.mintwise.llm.ollama;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.util.List;

import com.mintwise.llm.ChatPrompt;
import com.mintwise.llm.LlmClient;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Talks to a real Ollama on localhost:11434 with the real models. Not part of the normal build
 * (the root pom excludes the "ollama" tag). Needs: Ollama running, and
 * {@code ollama pull qwen3.5:4b} and {@code ollama pull qwen3-embedding:0.6b} done. Run it with:
 * <pre>
 * .\mvnw.cmd -pl mintwise-llm test "-Dgroups=ollama" "-Dtest.excludedTags=none"
 * </pre>
 * Same settings as assistant-service's application.properties.
 */
@Tag("ollama")
class OllamaSmokeTest {

	private final LlmClient client = OllamaLlmClient.create(new OllamaProperties("http://localhost:11434", "qwen3.5:4b",
			"qwen3-embedding:0.6b", 0.1, "30m", 4096,
			"Given a question about Indian income tax, retrieve passages from official tax law and guidance that answer it",
			Duration.ofSeconds(2), Duration.ofSeconds(120)));

	@Test
	void embeddingsHave1024NumbersAndLengthOne() {
		float[] query = client.embedQuery("What is the standard deduction in the new regime?");
		List<float[]> documents = client.embedDocuments(List.of("Standard deduction for salaried employees.",
				"Rebate under section 87A."));

		assertThat(query).hasSize(1024);
		assertThat(length(query)).isCloseTo(1.0, within(0.01));
		assertThat(documents).hasSize(2).allSatisfy(vector -> assertThat(vector).hasSize(1024));
	}

	/**
	 * With thinking on, a two-sentence answer took 88 seconds on this laptop. Without it, well under
	 * a minute even when the model has to be loaded first (about 7 seconds).
	 */
	@Test
	void shortAnswerComesBackQuicklyWithoutThinking() {
		ChatPrompt prompt = new ChatPrompt("Answer in at most two short sentences.", "What is an income tax return?");

		long start = System.nanoTime();
		String reply = client.chat(prompt);
		Duration took = Duration.ofNanos(System.nanoTime() - start);

		System.out.println("Chat reply in " + took.toMillis() + " ms: " + reply);
		assertThat(reply).isNotBlank().doesNotContain("<think>");
		assertThat(took).isLessThan(Duration.ofSeconds(60));
	}

	@Test
	void streamingSendsSeveralPieces() {
		List<String> pieces = client.streamChat(new ChatPrompt("Answer in one short sentence.", "Say hello."))
			.collectList()
			.block(Duration.ofSeconds(120));

		assertThat(pieces).hasSizeGreaterThan(1);
		assertThat(String.join("", pieces)).isNotBlank();
	}

	private static double length(float[] v) {
		double sum = 0;
		for (float x : v) {
			sum += (double) x * x;
		}
		return Math.sqrt(sum);
	}

}
