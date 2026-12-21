package com.mintwise.llm.ollama;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;

import com.mintwise.llm.ChatPrompt;
import com.mintwise.llm.ModelUnavailableException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * OllamaLlmClient against {@link FakeOllamaServer}: what it sends to Ollama, what it makes of the
 * answers, and how it reports Ollama being down, a missing model or a slow answer. No real Ollama
 * needed; the real one is checked by {@link OllamaSmokeTest}.
 */
class OllamaLlmClientTest {

	private static final String TASK = "Given a question about Indian income tax, retrieve passages that answer it";

	private static final ChatPrompt PROMPT = new ChatPrompt("You are a test.", "Say hello.");

	private static final String CHAT_JSON_REPLY = """
			{"model":"qwen3.5:4b","created_at":"2026-12-21T10:00:00Z",
			 "message":{"role":"assistant","content":"Hello there."},"done":true,"done_reason":"stop"}
			""";

	private FakeOllamaServer ollama;

	private OllamaLlmClient client;

	@BeforeEach
	void start() throws IOException {
		ollama = new FakeOllamaServer();
		client = OllamaLlmClient.create(properties(ollama.baseUrl(), Duration.ofSeconds(5)));
	}

	@AfterEach
	void stop() {
		ollama.close();
	}

	static OllamaProperties properties(String baseUrl, Duration readTimeout) {
		return new OllamaProperties(baseUrl, "qwen3.5:4b", "qwen3-embedding:0.6b", 0.1, "30m", 4096, TASK,
				Duration.ofSeconds(2), readTimeout);
	}

	// ---- What we send ----

	@Test
	void chatTurnsThinkingOffAndSendsConfiguredOptions() {
		ollama.respond(200, "application/json", CHAT_JSON_REPLY);

		String reply = client.chat(PROMPT);

		assertThat(reply).isEqualTo("Hello there.");
		JsonNode sent = ollama.lastRequest().json();
		assertThat(ollama.lastRequest().path()).isEqualTo("/api/chat");
		assertThat(sent.get("model").asString()).isEqualTo("qwen3.5:4b");
		// Must be present and false: if it is missing, Ollama turns thinking ON for qwen3.5.
		assertThat(sent.has("think")).isTrue();
		assertThat(sent.get("think").asBoolean()).isFalse();
		assertThat(sent.get("keep_alive").asString()).isEqualTo("30m");
		assertThat(sent.get("stream").asBoolean()).isFalse();
		assertThat(sent.get("options").get("temperature").asDouble()).isEqualTo(0.1);
		assertThat(sent.get("options").get("num_ctx").asInt()).isEqualTo(4096);
		assertThat(sent.get("messages").get(0).get("role").asString()).isEqualTo("system");
		assertThat(sent.get("messages").get(0).get("content").asString()).isEqualTo("You are a test.");
		assertThat(sent.get("messages").get(1).get("role").asString()).isEqualTo("user");
		assertThat(sent.get("messages").get(1).get("content").asString()).isEqualTo("Say hello.");
	}

	@Test
	void streamChatTurnsThinkingOffAndReturnsThePieces() {
		ollama.respond(200, "application/x-ndjson", """
				{"model":"qwen3.5:4b","created_at":"2026-12-21T10:00:00Z","message":{"role":"assistant","content":"Hel"},"done":false}
				{"model":"qwen3.5:4b","created_at":"2026-12-21T10:00:01Z","message":{"role":"assistant","content":"lo."},"done":false}
				{"model":"qwen3.5:4b","created_at":"2026-12-21T10:00:02Z","message":{"role":"assistant","content":""},"done":true,"done_reason":"stop","eval_count":2}
				""");

		List<String> pieces = client.streamChat(PROMPT).collectList().block(Duration.ofSeconds(10));

		// The empty last piece (Ollama's closing chunk with timings) is dropped.
		assertThat(pieces).containsExactly("Hel", "lo.");
		JsonNode sent = ollama.lastRequest().json();
		assertThat(sent.get("stream").asBoolean()).isTrue();
		assertThat(sent.get("think").asBoolean()).isFalse();
		assertThat(sent.get("options").get("num_ctx").asInt()).isEqualTo(4096);
	}

	@Test
	void queryGetsTheInstructionPrefix() {
		ollama.respond(200, "application/json", """
				{"model":"qwen3-embedding:0.6b","embeddings":[[0.6,0.8]]}
				""");

		float[] vector = client.embedQuery("What is section 87A?");

		assertThat(vector).containsExactly(0.6f, 0.8f);
		JsonNode sent = ollama.lastRequest().json();
		assertThat(ollama.lastRequest().path()).isEqualTo("/api/embed");
		assertThat(sent.get("model").asString()).isEqualTo("qwen3-embedding:0.6b");
		assertThat(sent.get("input").get(0).asString()).isEqualTo("Instruct: " + TASK + "\nQuery:What is section 87A?");
		assertThat(sent.get("keep_alive").asString()).isEqualTo("30m");
		assertThat(sent.get("truncate").asBoolean()).isFalse();
	}

	@Test
	void documentsAreSentAsTheyAreAndComeBackInOrder() {
		ollama.respond(200, "application/json", """
				{"model":"qwen3-embedding:0.6b","embeddings":[[1.0,0.0],[0.0,1.0]]}
				""");

		List<float[]> vectors = client.embedDocuments(List.of("first chunk", "second chunk"));

		assertThat(vectors).hasSize(2);
		assertThat(vectors.get(0)).containsExactly(1.0f, 0.0f);
		assertThat(vectors.get(1)).containsExactly(0.0f, 1.0f);
		JsonNode input = ollama.lastRequest().json().get("input");
		assertThat(input.get(0).asString()).isEqualTo("first chunk");
		assertThat(input.get(1).asString()).isEqualTo("second chunk");
	}

	@Test
	void noDocumentsMeansNoCall() {
		assertThat(client.embedDocuments(List.of())).isEmpty();
	}

	@Test
	void modelNamesComeFromConfiguration() {
		assertThat(client.modelNames().chatModel()).isEqualTo("qwen3.5:4b");
		assertThat(client.modelNames().embeddingModel()).isEqualTo("qwen3-embedding:0.6b");
	}

	// ---- Model not pulled: Ollama answers 404 ----

	@Test
	void chatWithModelNotPulledIsUnavailable() {
		ollama.respond(404, "application/json", "{\"error\":\"model 'qwen3.5:4b' not found\"}");

		assertThatThrownBy(() -> client.chat(PROMPT)).isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("ollama pull qwen3.5:4b");
	}

	@Test
	void embeddingWithModelNotPulledIsUnavailable() {
		ollama.respond(404, "application/json", "{\"error\":\"model 'qwen3-embedding:0.6b' not found\"}");

		assertThatThrownBy(() -> client.embedQuery("q")).isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("ollama pull qwen3-embedding:0.6b");
	}

	@Test
	void streamWithModelNotPulledIsUnavailable() {
		ollama.respond(404, "application/json", "{\"error\":\"model 'qwen3.5:4b' not found\"}");

		assertThatThrownBy(() -> client.streamChat(PROMPT).blockLast(Duration.ofSeconds(10)))
			.isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("ollama pull qwen3.5:4b");
	}

	@Test
	void ollamaFailingToRunTheModelIsUnavailable() {
		ollama.respond(500, "application/json", "{\"error\":\"model requires more system memory\"}");

		assertThatThrownBy(() -> client.chat(PROMPT)).isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("HTTP 500");
	}

	// ---- Ollama not running ----

	@Test
	void ollamaNotRunningIsUnavailableAtOnceWithoutRetries() throws IOException {
		OllamaLlmClient noOllama = OllamaLlmClient.create(properties(urlOfClosedPort(), Duration.ofSeconds(5)));

		long start = System.nanoTime();
		assertThatThrownBy(() -> noOllama.chat(PROMPT)).isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("not reachable");
		// Spring AI's default would retry 10 times with waits of 2 s and more. One attempt is fast.
		assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));

		assertThatThrownBy(() -> noOllama.embedDocuments(List.of("d"))).isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("not reachable");
		assertThatThrownBy(() -> noOllama.streamChat(PROMPT).blockLast(Duration.ofSeconds(10)))
			.isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("not reachable");
	}

	// ---- Too slow ----

	@Test
	void answerSlowerThanTheReadTimeoutIsUnavailable() {
		OllamaLlmClient impatient = OllamaLlmClient.create(properties(ollama.baseUrl(), Duration.ofMillis(300)));
		ollama.delayAnswers(Duration.ofSeconds(2));
		ollama.respond(200, "application/json", CHAT_JSON_REPLY);

		assertThatThrownBy(() -> impatient.chat(PROMPT)).isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("did not answer within");
		assertThatThrownBy(() -> impatient.streamChat(PROMPT).blockLast(Duration.ofSeconds(10)))
			.isInstanceOf(ModelUnavailableException.class)
			.hasMessageContaining("did not answer within");
	}

	/** A localhost URL where nothing listens: open a free port, then close it again. */
	private static String urlOfClosedPort() throws IOException {
		try (ServerSocket socket = new ServerSocket(0)) {
			return "http://127.0.0.1:" + socket.getLocalPort();
		}
	}

}
