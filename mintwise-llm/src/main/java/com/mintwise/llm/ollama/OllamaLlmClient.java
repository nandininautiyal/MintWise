package com.mintwise.llm.ollama;

import java.net.http.HttpClient;
import java.util.List;
import java.util.function.Supplier;

import com.mintwise.llm.ChatPrompt;
import com.mintwise.llm.LlmClient;
import com.mintwise.llm.ModelNames;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.reactive.JdkClientHttpConnector;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

/**
 * {@link LlmClient} for a local Ollama, built on Spring AI's Ollama clients ({@link OllamaChatModel},
 * {@link OllamaEmbeddingModel}). Spring AI types stay inside this class.
 * <p>
 * Choices that differ from Spring AI's defaults, each on purpose:
 * <ul>
 * <li><b>Thinking off</b> ({@code disableThinking()}, sent as {@code "think": false}). Ollama turns
 * thinking ON for models that support it when the request doesn't say (Spring AI's Ollama chat docs,
 * "Thinking Mode"). On this laptop thinking made a two-sentence answer take 88 seconds.</li>
 * <li><b>No retries.</b> Spring AI's default retries a failed chat call 10 times, waiting 2 s, then
 * 10 s, ... up to 3 minutes between tries (RetryUtils.DEFAULT_RETRY_TEMPLATE). With Ollama stopped,
 * a request would hang for many minutes. We fail at once and tell the caller.</li>
 * <li><b>Explicit timeouts</b> on both HTTP clients (blocking and streaming), from configuration.</li>
 * <li><b>Typed HTTP errors.</b> Spring's {@link DefaultResponseErrorHandler} instead of Spring AI's,
 * so a 404 keeps its status code and {@link OllamaErrors} can say "model not installed".</li>
 * </ul>
 */
public class OllamaLlmClient implements LlmClient {

	private final OllamaChatModel chatModel;

	private final OllamaEmbeddingModel embeddingModel;

	private final OllamaProperties properties;

	OllamaLlmClient(OllamaChatModel chatModel, OllamaEmbeddingModel embeddingModel, OllamaProperties properties) {
		this.chatModel = chatModel;
		this.embeddingModel = embeddingModel;
		this.properties = properties;
	}

	/** Builds the HTTP clients and Spring AI models from the settings. Doesn't contact Ollama yet. */
	public static OllamaLlmClient create(OllamaProperties properties) {
		HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build();

		// Blocking calls: chat and embeddings.
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(properties.readTimeout());
		// Streaming chat.
		JdkClientHttpConnector connector = new JdkClientHttpConnector(httpClient);
		connector.setReadTimeout(properties.readTimeout());

		OllamaApi api = OllamaApi.builder()
			.baseUrl(properties.baseUrl())
			.restClientBuilder(RestClient.builder().requestFactory(requestFactory))
			.webClientBuilder(WebClient.builder().clientConnector(connector))
			.responseErrorHandler(new DefaultResponseErrorHandler())
			.build();

		OllamaChatModel chatModel = OllamaChatModel.builder()
			.ollamaApi(api)
			.options(chatOptions(properties))
			.retryTemplate(new RetryTemplate(RetryPolicy.withMaxRetries(0)))
			.build();

		OllamaEmbeddingModel embeddingModel = OllamaEmbeddingModel.builder()
			.ollamaApi(api)
			.options(embeddingOptions(properties))
			.build();

		return new OllamaLlmClient(chatModel, embeddingModel, properties);
	}

	/** Sent with every chat request. Package-private so a test can check them. */
	static OllamaChatOptions chatOptions(OllamaProperties properties) {
		return OllamaChatOptions.builder()
			.model(properties.chatModel())
			.temperature(properties.temperature())
			.keepAlive(properties.keepAlive())
			.numCtx(properties.numCtx())
			.disableThinking()
			.build();
	}

	/** Sent with every embedding request. Package-private so a test can check them. */
	static OllamaEmbeddingOptions embeddingOptions(OllamaProperties properties) {
		return OllamaEmbeddingOptions.builder()
			.model(properties.embeddingModel())
			.keepAlive(properties.keepAlive())
			// Fail loudly instead of silently cutting off the end of a text that's too long. Our
			// chunks are at most about 500 tokens, far below the window, so this should never happen.
			.truncate(false)
			.build();
	}

	@Override
	public List<float[]> embedDocuments(List<String> documents) {
		if (documents.isEmpty()) {
			return List.of();
		}
		return embed(documents);
	}

	@Override
	public float[] embedQuery(String question) {
		return embed(List.of(QueryInstruction.format(properties.queryInstruction(), question))).getFirst();
	}

	private List<float[]> embed(List<String> texts) {
		EmbeddingResponse response = call(properties.embeddingModel(),
				() -> embeddingModel.call(new EmbeddingRequest(texts, null)));
		List<Embedding> results = response.getResults();
		if (results.size() != texts.size()) {
			throw new IllegalStateException(
					"Ollama returned " + results.size() + " embeddings for " + texts.size() + " texts");
		}
		return results.stream().map(Embedding::getOutput).toList();
	}

	@Override
	public String chat(ChatPrompt prompt) {
		ChatResponse response = call(properties.chatModel(), () -> chatModel.call(toSpringAiPrompt(prompt)));
		return textOf(response);
	}

	@Override
	public Flux<String> streamChat(ChatPrompt prompt) {
		return chatModel.stream(toSpringAiPrompt(prompt))
			.map(OllamaLlmClient::textOf)
			// Ollama's last chunk (with the timing figures) has no text; skip empty pieces.
			.filter(text -> !text.isEmpty())
			.onErrorMap(RuntimeException.class, error -> translate(error, properties.chatModel()));
	}

	@Override
	public ModelNames modelNames() {
		return new ModelNames(properties.chatModel(), properties.embeddingModel());
	}

	private static Prompt toSpringAiPrompt(ChatPrompt prompt) {
		// No options here: the model's default options (chatOptions above) apply to every call.
		return new Prompt(List.of(new SystemMessage(prompt.system()), new UserMessage(prompt.user())));
	}

	/** The answer text, or "" if this response (or stream piece) has none. */
	private static String textOf(ChatResponse response) {
		if (response.getResult() == null) {
			return "";
		}
		String text = response.getResult().getOutput().getText();
		return (text != null) ? text : "";
	}

	private <T> T call(String model, Supplier<T> request) {
		try {
			return request.get();
		}
		catch (RuntimeException error) {
			throw translate(error, model);
		}
	}

	private RuntimeException translate(RuntimeException error, String model) {
		return OllamaErrors.translate(error, model, properties.baseUrl(), properties.readTimeout());
	}

}
