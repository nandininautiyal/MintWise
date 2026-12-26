package com.mintwise.llm.ollama;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mintwise.llm.ChatPrompt;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.reactive.JdkClientHttpConnector;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Task A2: how fast are the candidate models on this laptop? Measures speed only, not answer quality
 * (that is task A7). Takes many minutes and keeps the CPU busy, so it is not part of the normal
 * build. Needs a running Ollama with the three models pulled. From the repository root:
 * <pre>
 * .\mvnw.cmd -pl mintwise-llm test "-Dgroups=benchmark" "-Dtest=OllamaBenchmark" "-Dtest.excludedTags=none"
 * </pre>
 * Prints the results and writes them to mintwise-llm/target/benchmark-results.md.
 * <p>
 * It builds its own Spring AI models because LlmClient hides Ollama's timing figures. The options
 * sent to Ollama are the real ones, from {@link OllamaLlmClient#chatOptions}.
 */
@Tag("benchmark")
class OllamaBenchmark {

	private static final String BASE_URL = "http://localhost:11434";

	private static final String EMBEDDING_MODEL = "qwen3-embedding:0.6b";

	private static final List<String> CHAT_MODELS = List.of("qwen3.5:4b", "qwen3.5:2b");

	private static final List<Integer> CHUNK_COUNTS = List.of(4, 3, 2);

	private static final int RUNS = 3;

	private static final int EMBEDDING_BATCH = 16;

	// The pass mark, decided before measuring.
	private static final double MAX_FIRST_TOKEN_SECONDS = 20;

	private static final double MAX_TOTAL_SECONDS = 45;

	/** Longer than the app's 120 s, so a very slow run is recorded instead of failing. */
	private static final Duration READ_TIMEOUT = Duration.ofMinutes(5);

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

	private final OllamaApi api = ollamaApi();

	private final StringBuilder report = new StringBuilder();

	/**
	 * One streamed answer. Seconds from our stopwatch: firstToken, total. Everything else is Ollama's
	 * own figure.
	 */
	private record ChatRun(double firstToken, double total, double load, int promptTokens, double promptSeconds,
			int answerTokens, double answerSeconds, int words) {

		double readingSpeed() {
			return promptTokens / promptSeconds;
		}

		double writingSpeed() {
			return answerTokens / answerSeconds;
		}

	}

	@Test
	void measureSpeed() throws Exception {
		List<String> summary = new ArrayList<>();
		line("## Every chat run");
		line("");
		line("| Model | Chunks | Run | First token s | Total s | Load s | Prompt tokens | Prompt s | Read tok/s | "
				+ "Answer tokens | Write tok/s | Words |");
		line("|---|---|---|---|---|---|---|---|---|---|---|---|");
		for (String model : CHAT_MODELS) {
			OllamaChatModel chatModel = chatModel(model);
			for (int chunks : CHUNK_COUNTS) {
				// The warm-up call starts with nothing loaded and nothing cached. So it also gives the
				// cold load time, and the token count and reading speed of the whole prompt.
				unloadAllModels();
				ChatRun cold = run(chatModel, chunks);
				line(row(model, chunks, "cold", cold));

				List<ChatRun> runs = new ArrayList<>();
				for (int i = 1; i <= RUNS; i++) {
					ChatRun run = run(chatModel, chunks);
					runs.add(run);
					line(row(model, chunks, String.valueOf(i), run));
				}
				summary.add(summaryRow(model, chunks, cold, runs));
			}
		}

		line("");
		line("## Chat summary: median / slowest of " + RUNS + " warm runs");
		line("");
		line("| Model | Chunks | Whole prompt tokens (cold call) | Cold load s | First token s | Read tok/s, cold call | "
				+ "Write tok/s | Total s | Pass mark |");
		line("|---|---|---|---|---|---|---|---|---|");
		summary.forEach(this::line);

		measureEmbeddings();
		Files.writeString(Path.of("target", "benchmark-results.md"), report.toString());
	}

	private void measureEmbeddings() throws Exception {
		unloadAllModels();
		OllamaEmbeddingModel model = OllamaEmbeddingModel.builder()
			.ollamaApi(api)
			.options(OllamaLlmClient.embeddingOptions(properties(CHAT_MODELS.getFirst())))
			.build();
		line("");
		line("## Embeddings: " + EMBEDDING_MODEL + ", batches of " + EMBEDDING_BATCH);
		line("");
		line("| Run | Seconds | Chunks/s | Average tokens per text |");
		line("|---|---|---|---|");

		List<Double> speeds = new ArrayList<>();
		for (int i = 0; i <= RUNS; i++) {
			List<String> texts = BenchmarkPrompts.embeddingTexts(EMBEDDING_BATCH, uniqueId());
			long start = System.nanoTime();
			EmbeddingResponse response = model.call(new EmbeddingRequest(texts, null));
			double seconds = secondsSince(start);
			assertThat(response.getResults()).hasSize(EMBEDDING_BATCH);

			double speed = EMBEDDING_BATCH / seconds;
			if (i > 0) {
				speeds.add(speed);
			}
			line(format("| %s | %.1f | %.2f | %d |", (i == 0) ? "warm-up (includes load)" : i, seconds, speed,
					response.getMetadata().getUsage().getPromptTokens() / EMBEDDING_BATCH));
		}
		line("");
		line(format("Chunks per second, median / slowest: %.2f / %.2f", median(speeds),
				speeds.stream().mapToDouble(Double::doubleValue).min().orElseThrow()));
	}

	/** Streams one answer and times it. */
	private ChatRun run(OllamaChatModel model, int chunks) {
		ChatPrompt chatPrompt = BenchmarkPrompts.chatPrompt(chunks, uniqueId());
		Prompt prompt = new Prompt(
				List.of(new SystemMessage(chatPrompt.system()), new UserMessage(chatPrompt.user())));

		StringBuilder answer = new StringBuilder();
		double firstToken = -1;
		ChatResponseMetadata timings = null;
		long start = System.nanoTime();
		for (ChatResponse piece : model.stream(prompt).toIterable()) {
			String text = (piece.getResult() != null) ? piece.getResult().getOutput().getText() : null;
			if (text != null && !text.isEmpty()) {
				if (firstToken < 0) {
					firstToken = secondsSince(start);
				}
				answer.append(text);
			}
			// Only the last piece carries Ollama's timing figures.
			if (piece.getMetadata().get("eval-duration") != null) {
				timings = piece.getMetadata();
			}
		}
		double total = secondsSince(start);

		assertThat(answer.toString()).isNotBlank().doesNotContain("<think>");
		assertThat(timings).as("Ollama's timing figures").isNotNull();
		return new ChatRun(firstToken, total, seconds(timings, "load-duration"), count(timings, "prompt-eval-count"),
				seconds(timings, "prompt-eval-duration"), count(timings, "eval-count"),
				seconds(timings, "eval-duration"), answer.toString().trim().split("\\s+").length);
	}

	private static String row(String model, int chunks, String name, ChatRun run) {
		return format("| %s | %d | %s | %.1f | %.1f | %.1f | %d | %.1f | %.1f | %d | %.1f | %d |", model, chunks, name,
				run.firstToken(), run.total(), run.load(), run.promptTokens(), run.promptSeconds(), run.readingSpeed(),
				run.answerTokens(), run.writingSpeed(), run.words());
	}

	private static String summaryRow(String model, int chunks, ChatRun cold, List<ChatRun> runs) {
		double firstToken = median(runs, ChatRun::firstToken);
		double total = median(runs, ChatRun::total);
		boolean pass = firstToken <= MAX_FIRST_TOKEN_SECONDS && total <= MAX_TOTAL_SECONDS;
		return format("| %s | %d | %d | %.1f | %.1f / %.1f | %.1f | %.1f / %.1f | %.1f / %.1f | %s |", model, chunks,
				cold.promptTokens(), cold.load(), firstToken, max(runs, ChatRun::firstToken), cold.readingSpeed(),
				median(runs, ChatRun::writingSpeed), runs.stream().mapToDouble(ChatRun::writingSpeed).min().orElseThrow(),
				total, max(runs, ChatRun::total), pass ? "pass" : "FAIL");
	}

	/** Asks Ollama to drop every loaded model (what "ollama stop" does) and waits until they are gone. */
	private void unloadAllModels() throws IOException, InterruptedException {
		Matcher loaded = Pattern.compile("\"model\":\"([^\"]+)\"").matcher(loadedModels());
		while (loaded.find()) {
			String body = "{\"model\":\"" + loaded.group(1) + "\",\"keep_alive\":0}";
			http.send(HttpRequest.newBuilder(URI.create(BASE_URL + "/api/generate"))
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.build(), HttpResponse.BodyHandlers.ofString());
		}
		for (int i = 0; i < 30; i++) {
			if (!loadedModels().contains("\"model\":")) {
				return;
			}
			Thread.sleep(1000);
		}
		throw new IllegalStateException("Models are still loaded after 30 s: " + loadedModels());
	}

	private String loadedModels() throws IOException, InterruptedException {
		return http
			.send(HttpRequest.newBuilder(URI.create(BASE_URL + "/api/ps")).build(),
					HttpResponse.BodyHandlers.ofString())
			.body();
	}

	private OllamaChatModel chatModel(String model) {
		return OllamaChatModel.builder().ollamaApi(api).options(OllamaLlmClient.chatOptions(properties(model))).build();
	}

	private OllamaApi ollamaApi() {
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(http);
		requestFactory.setReadTimeout(READ_TIMEOUT);
		JdkClientHttpConnector connector = new JdkClientHttpConnector(http);
		connector.setReadTimeout(READ_TIMEOUT);
		return OllamaApi.builder()
			.baseUrl(BASE_URL)
			.restClientBuilder(RestClient.builder().requestFactory(requestFactory))
			.webClientBuilder(WebClient.builder().clientConnector(connector))
			.build();
	}

	/** Same values as assistant-service's application.properties, except the longer read timeout. */
	private static OllamaProperties properties(String chatModel) {
		return new OllamaProperties(BASE_URL, chatModel, EMBEDDING_MODEL, 0.1, "30m", 4096, "not used here",
				Duration.ofSeconds(2), READ_TIMEOUT);
	}

	private static String uniqueId() {
		return UUID.randomUUID().toString().substring(0, 8);
	}

	private static double seconds(ChatResponseMetadata metadata, String key) {
		Duration duration = metadata.get(key);
		return duration.toNanos() / 1e9;
	}

	private static int count(ChatResponseMetadata metadata, String key) {
		Number number = metadata.get(key);
		return number.intValue();
	}

	private static double secondsSince(long startNanos) {
		return (System.nanoTime() - startNanos) / 1e9;
	}

	private static double median(List<ChatRun> runs, ToDoubleFunction<ChatRun> figure) {
		return median(runs.stream().map(figure::applyAsDouble).toList());
	}

	/** The middle value; RUNS is odd, so there always is one. */
	private static double median(List<Double> values) {
		return values.stream().sorted().toList().get(values.size() / 2);
	}

	private static double max(List<ChatRun> runs, ToDoubleFunction<ChatRun> figure) {
		return runs.stream().mapToDouble(figure).max().orElseThrow();
	}

	private static String format(String format, Object... args) {
		return String.format(Locale.ROOT, format, args);
	}

	/** Prints at once, so progress is visible and figures survive if a later run fails. */
	private void line(String text) {
		System.out.println(text);
		report.append(text).append('\n');
	}

}
