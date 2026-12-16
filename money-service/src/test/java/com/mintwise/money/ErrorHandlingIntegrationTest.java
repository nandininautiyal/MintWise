package com.mintwise.money;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Checks that money-service picks up mintwise-common's correlation-ID filter and error handler
 * just by depending on the library (task 1, "done when").
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class ErrorHandlingIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void unknownUrlReturnsProblemDetailsWithCorrelationId() throws Exception {
		// Since task 2 every URL needs a token; without one this would be a 401 (see SecurityIntegrationTest).
		String token = DevTokens.userToken(mockMvc, "dev-user-1");

		mockMvc.perform(get("/does-not-exist").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isNotFound())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().exists("X-Correlation-Id"))
			.andExpect(jsonPath("$.type").value("https://mintwise.dev/errors/not-found"))
			.andExpect(jsonPath("$.status").value(404))
			.andExpect(jsonPath("$.code").value("NOT_FOUND"))
			.andExpect(jsonPath("$.correlationId").isNotEmpty());
	}

	@Test
	void successfulResponseAlsoHasCorrelationIdHeader() throws Exception {
		mockMvc.perform(get("/actuator/health"))
			.andExpect(status().isOk())
			.andExpect(header().exists("X-Correlation-Id"));
	}

}
