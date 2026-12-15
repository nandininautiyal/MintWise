package com.mintwise.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mintwise.common.correlation.CorrelationId;
import com.mintwise.common.testapp.TestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Boots {@link TestApplication}, so the filter and handler arrive through auto-configuration
 * (this also proves the AutoConfiguration.imports file works), then checks each error shape.
 */
@SpringBootTest(classes = TestApplication.class)
@AutoConfigureMockMvc
class GlobalExceptionHandlerTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void apiExceptionBecomesProblemDetail() throws Exception {
		MvcResult result = mockMvc.perform(get("/test/not-found"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.type").value("https://mintwise.dev/errors/not-found"))
			.andExpect(jsonPath("$.title").value("Resource not found"))
			.andExpect(jsonPath("$.status").value(404))
			.andExpect(jsonPath("$.code").value("NOT_FOUND"))
			.andExpect(jsonPath("$.detail").value("Goal 42 not found"))
			.andReturn();

		assertCorrelationIdInBodyMatchesHeader(result);
	}

	@Test
	void unknownUrlBecomesNotFoundProblemDetail() throws Exception {
		MvcResult result = mockMvc.perform(get("/no-such-endpoint"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("NOT_FOUND"))
			.andReturn();

		assertCorrelationIdInBodyMatchesHeader(result);
	}

	@Test
	void validationFailureListsEachBadField() throws Exception {
		MvcResult result = mockMvc
			.perform(post("/test/validated").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.type").value("https://mintwise.dev/errors/validation-failed"))
			.andExpect(jsonPath("$.title").value("Request validation failed"))
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("name"))
			.andExpect(jsonPath("$.errors[0].message").value("must not be blank"))
			.andReturn();

		assertCorrelationIdInBodyMatchesHeader(result);
	}

	@Test
	void unreadableJsonIsValidationFailure() throws Exception {
		mockMvc.perform(post("/test/validated").contentType(MediaType.APPLICATION_JSON).content("{not json"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void wrongHttpMethodUsesStatusNameAsCode() throws Exception {
		mockMvc.perform(post("/test/not-found"))
			.andExpect(status().isMethodNotAllowed())
			.andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
	}

	@Test
	void unexpectedExceptionHidesItsMessage() throws Exception {
		MvcResult result = mockMvc.perform(get("/test/unexpected"))
			.andExpect(status().isInternalServerError())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
			.andReturn();

		assertThat(result.getResponse().getContentAsString()).doesNotContain("secret internal detail");
		assertCorrelationIdInBodyMatchesHeader(result);
	}

	@Test
	void correlationIdFromCallerIsEchoedInHeaderAndBody() throws Exception {
		mockMvc.perform(get("/test/not-found").header(CorrelationId.HEADER, "from-ingestion-123"))
			.andExpect(header().string(CorrelationId.HEADER, "from-ingestion-123"))
			.andExpect(jsonPath("$.correlationId").value("from-ingestion-123"));
	}

	private static void assertCorrelationIdInBodyMatchesHeader(MvcResult result) throws Exception {
		String headerId = result.getResponse().getHeader(CorrelationId.HEADER);
		String bodyId = JsonPath.read(result.getResponse().getContentAsString(), "$.correlationId");
		assertThat(headerId).isNotBlank();
		assertThat(bodyId).isEqualTo(headerId);
	}

}
