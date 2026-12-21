package com.mintwise.assistant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import com.mintwise.llm.ChatPrompt;
import com.mintwise.llm.LlmClient;
import com.mintwise.llm.ModelNames;
import com.mintwise.llm.ModelUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import reactor.core.publisher.Flux;

/**
 * When the model can't answer (Ollama stopped, model not pulled), callers get 503
 * MODEL_UNAVAILABLE problem details, not a 500. The LlmClient here always fails the way
 * OllamaLlmClient does; OllamaLlmClientTest in mintwise-llm checks that it really does.
 */
@Import({ TestcontainersConfiguration.class, ModelUnavailableIntegrationTest.UnavailableLlmConfiguration.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class ModelUnavailableIntegrationTest {

	private static final String DETAIL = "The model 'qwen3.5:4b' is not installed in Ollama. Run: ollama pull qwen3.5:4b";

	/** An LlmClient whose every call fails like OllamaLlmClient does when the model isn't pulled. */
	@TestConfiguration(proxyBeanMethods = false)
	static class UnavailableLlmConfiguration {

		@Bean
		LlmClient unavailableLlmClient() {
			return new LlmClient() {

				@Override
				public List<float[]> embedDocuments(List<String> documents) {
					throw unavailable();
				}

				@Override
				public float[] embedQuery(String question) {
					throw unavailable();
				}

				@Override
				public String chat(ChatPrompt prompt) {
					throw unavailable();
				}

				@Override
				public Flux<String> streamChat(ChatPrompt prompt) {
					return Flux.error(unavailable());
				}

				@Override
				public ModelNames modelNames() {
					return new ModelNames("qwen3.5:4b", "qwen3-embedding:0.6b");
				}

			};
		}

		private static ModelUnavailableException unavailable() {
			return new ModelUnavailableException(DETAIL, new RuntimeException("404 from Ollama"));
		}

	}

	@Autowired
	private MockMvc mockMvc;

	@Value("${mintwise.security.dev-jwt-secret}")
	private String devSecret;

	@Test
	void chatGives503ModelUnavailableProblemDetails() throws Exception {
		mockMvc.perform(post("/dev/llm/chat").header(HttpHeaders.AUTHORIZATION, bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"prompt\":\"Say hello.\"}"))
			.andExpect(status().isServiceUnavailable())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().exists("X-Correlation-Id"))
			.andExpect(jsonPath("$.type").value("https://mintwise.dev/errors/model-unavailable"))
			.andExpect(jsonPath("$.status").value(503))
			.andExpect(jsonPath("$.code").value("MODEL_UNAVAILABLE"))
			.andExpect(jsonPath("$.title").value("Language model unavailable"))
			.andExpect(jsonPath("$.detail").value(DETAIL))
			.andExpect(jsonPath("$.correlationId").isNotEmpty());
	}

	@Test
	void embedGives503Too() throws Exception {
		mockMvc.perform(post("/dev/llm/embed").header(HttpHeaders.AUTHORIZATION, bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"text\":\"standard deduction\"}"))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.code").value("MODEL_UNAVAILABLE"));
	}

	private String bearer() {
		return "Bearer " + DevTokens.sign(devSecret, "dev-user-1");
	}

}
