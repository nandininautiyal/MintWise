package com.mintwise.assistant.dev;

import java.util.ArrayList;
import java.util.List;

import com.mintwise.llm.ChatPrompt;
import com.mintwise.llm.LlmClient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dev-only endpoints to try the models by hand and see how long they take (task A1). They need a
 * token like everything else: get one from money-service's {@code POST /dev/token}.
 * <p>
 * Not a feature: nothing else calls these, and they don't exist outside the dev profile.
 */
@RestController
@Profile("dev")
@RequestMapping("/dev/llm")
public class DevLlmController {

	/** Fixed system prompt for trying the chat model. The real one arrives in task A7. */
	static final String SYSTEM_PROMPT = "You are a helpful assistant. Answer briefly, in plain English.";

	private final LlmClient llmClient;

	public DevLlmController(LlmClient llmClient) {
		this.llmClient = llmClient;
	}

	/**
	 * @param text what to embed
	 * @param query true: embed it as a search question (with the model's instruction in front);
	 *        false or missing: as a document, unchanged
	 */
	public record EmbedRequest(@NotBlank @Size(max = 8000) String text, Boolean query) {
	}

	public record EmbedResponse(int dimensions, List<Float> first5, String model, long millis) {
	}

	public record ChatRequest(@NotBlank @Size(max = 4000) String prompt) {
	}

	public record ChatResponse(String reply, String model, long millis) {
	}

	@PostMapping("/embed")
	public EmbedResponse embed(@Valid @RequestBody EmbedRequest request) {
		long start = System.nanoTime();
		float[] vector = Boolean.TRUE.equals(request.query()) ? llmClient.embedQuery(request.text())
				: llmClient.embedDocuments(List.of(request.text())).getFirst();
		long millis = millisSince(start);

		List<Float> first5 = new ArrayList<>();
		for (int i = 0; i < Math.min(5, vector.length); i++) {
			first5.add(vector[i]);
		}
		return new EmbedResponse(vector.length, first5, llmClient.modelNames().embeddingModel(), millis);
	}

	@PostMapping("/chat")
	public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
		long start = System.nanoTime();
		String reply = llmClient.chat(new ChatPrompt(SYSTEM_PROMPT, request.prompt()));
		return new ChatResponse(reply, llmClient.modelNames().chatModel(), millisSince(start));
	}

	private static long millisSince(long startNanos) {
		return (System.nanoTime() - startNanos) / 1_000_000;
	}

}
