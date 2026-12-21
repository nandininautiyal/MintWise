package com.mintwise.assistant;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mintwise.llm.FakeLlmClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Task A1: the dev endpoints /dev/llm/embed and /dev/llm/chat, with FakeLlmClient instead of Ollama.
 * Same imports and profiles as SecurityIntegrationTest, so both share one Spring context.
 */
@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class DevLlmIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Value("${mintwise.security.dev-jwt-secret}")
	private String devSecret;

	@Test
	void embedReturnsDimensionsFirstFiveModelAndTime() throws Exception {
		mockMvc.perform(post("/dev/llm/embed").header(HttpHeaders.AUTHORIZATION, bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"text\":\"standard deduction\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dimensions").value(FakeLlmClient.DIMENSIONS))
			.andExpect(jsonPath("$.first5", hasSize(5)))
			.andExpect(jsonPath("$.model").value("fake-embedding"))
			.andExpect(jsonPath("$.millis", greaterThanOrEqualTo(0)));
	}

	@Test
	void embedAsQueryWorksToo() throws Exception {
		mockMvc.perform(post("/dev/llm/embed").header(HttpHeaders.AUTHORIZATION, bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"text\":\"What is section 87A?\",\"query\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dimensions").value(FakeLlmClient.DIMENSIONS));
	}

	@Test
	void chatReturnsReplyModelAndTime() throws Exception {
		mockMvc.perform(post("/dev/llm/chat").header(HttpHeaders.AUTHORIZATION, bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"prompt\":\"Say hello.\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reply").value(FakeLlmClient.REPLY))
			.andExpect(jsonPath("$.model").value("fake-chat"))
			.andExpect(jsonPath("$.millis", greaterThanOrEqualTo(0)));
	}

	@Test
	void bothNeedAToken() throws Exception {
		mockMvc.perform(post("/dev/llm/embed").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"x\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		mockMvc.perform(post("/dev/llm/chat").contentType(MediaType.APPLICATION_JSON).content("{\"prompt\":\"x\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	void blankTextIs400() throws Exception {
		mockMvc.perform(post("/dev/llm/embed").header(HttpHeaders.AUTHORIZATION, bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"text\":\"  \"}"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("text"));
	}

	@Test
	void blankPromptIs400() throws Exception {
		mockMvc.perform(post("/dev/llm/chat").header(HttpHeaders.AUTHORIZATION, bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"prompt\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	private String bearer() {
		return "Bearer " + DevTokens.sign(devSecret, "dev-user-1");
	}

}
