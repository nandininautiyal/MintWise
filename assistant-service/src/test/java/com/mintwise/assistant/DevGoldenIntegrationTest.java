package com.mintwise.assistant;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Task A5: /dev/golden, on the small golden set in src/test/resources/eval. */
@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class DevGoldenIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Value("${mintwise.security.dev-jwt-secret}")
	private String devSecret;

	@Test
	void showsUnverifiedEntriesNextToTheirExpectedText() throws Exception {
		mockMvc.perform(get("/dev/golden").header(HttpHeaders.AUTHORIZATION, bearer()))
			.andExpect(status().isOk())
			.andExpect(content().contentType("text/plain;charset=UTF-8"))
			.andExpect(content().string(containsString("1 of 3 entries verified, 1 without a question. Showing 1.")))
			.andExpect(content().string(containsString("How much in a big city?")))
			.andExpect(content().string(containsString("Key facts: 50% / half\n")))
			.andExpect(content().string(containsString("the answer must mention the OLD regime")))
			.andExpect(content().string(containsString("https://example.org/rule-1")))
			.andExpect(content().string(containsString("Location: Big city. | Percentage: 50%")))
			.andExpect(content().string(not(containsString("Which fund?"))));
	}

	@Test
	void allAlsoShowsVerifiedEntriesAndIdShowsOne() throws Exception {
		mockMvc.perform(get("/dev/golden?all=true").header(HttpHeaders.AUTHORIZATION, bearer()))
			.andExpect(content().string(containsString("Which fund?")))
			.andExpect(content().string(containsString("PRODUCT_PICK")));
		mockMvc.perform(get("/dev/golden?id=fund").header(HttpHeaders.AUTHORIZATION, bearer()))
			.andExpect(content().string(containsString("Which fund?")))
			.andExpect(content().string(not(containsString("big city"))));
		mockMvc.perform(get("/dev/golden?id=nothing").header(HttpHeaders.AUTHORIZATION, bearer()))
			.andExpect(status().isNotFound());
	}

	@Test
	void needsAToken() throws Exception {
		mockMvc.perform(get("/dev/golden")).andExpect(status().isUnauthorized());
	}

	private String bearer() {
		return "Bearer " + DevTokens.sign(devSecret, "dev-user-1");
	}

}
