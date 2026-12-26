package com.mintwise.assistant.knowledge.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.mintwise.assistant.knowledge.domain.Chunk;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * Compares the token estimate with the embedding model's own count for 20 random chunks. Not part of the
 * normal build. Needs corpus/raw and a running Ollama with qwen3-embedding:0.6b. Run it with:
 * <pre>
 * .\mvnw.cmd -pl assistant-service -am test "-Dgroups=ollama" "-Dtest.excludedTags=none" "-Dtest=TokenEstimateAccuracyTest" "-Dsurefire.failIfNoSpecifiedTests=false"
 * </pre>
 */
@Tag("ollama")
class TokenEstimateAccuracyTest {

	private static final int SAMPLE_SIZE = 20;

	/** This seed picks none of the 20 chunks that TokenEstimator's two numbers were fitted on. */
	private static final long SEED = 2031;

	private final RestClient ollama = RestClient.create("http://localhost:11434");

	/** The part of Ollama's answer we need; it counts one extra token that ends the text. */
	private record EmbedResponse(int prompt_eval_count) {
	}

	@Test
	void estimateIsCloseToTheRealCount() throws IOException {
		List<Chunk> chunks = new ArrayList<>(RealCorpus.chunks());
		Collections.shuffle(chunks, new Random(SEED));

		double sum = 0;
		double worst = 0;
		for (Chunk chunk : chunks.subList(0, SAMPLE_SIZE)) {
			int real = ollama.post()
				.uri("/api/embed")
				.body(Map.of("model", "qwen3-embedding:0.6b", "input", chunk.textToEmbed()))
				.retrieve()
				.body(EmbedResponse.class)
				.prompt_eval_count();
			double error = 100.0 * (chunk.tokenCount() - real) / real;
			System.out.printf("%-45s estimate %4d, real %4d, error %+.1f%%%n", chunk.sectionRef(), chunk.tokenCount(), real,
					error);
			sum += Math.abs(error);
			worst = Math.max(worst, Math.abs(error));
		}
		System.out.printf("Average error %.1f%%, worst error %.1f%%%n", sum / SAMPLE_SIZE, worst);
		assertThat(sum / SAMPLE_SIZE).isLessThan(10);
	}

}
