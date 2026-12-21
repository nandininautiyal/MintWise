package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Task 9: in the dev profile the OpenAPI spec and Swagger UI open without a token, document only
 * the public API, and offer bearer-token login. (Without dev, see DevTokenAbsentTest.)
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class OpenApiIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void specIsServedWithoutATokenAndListsOnlyThePublicApi() throws Exception {
		String spec = mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();

		Map<String, Object> paths = JsonPath.read(spec, "$.paths");
		assertThat(paths).containsKeys("/api/v1/me", "/api/v1/goals", "/api/v1/goals/{id}", "/api/v1/goals/{id}/plan",
				"/api/v1/transactions", "/api/v1/spending/summary");
		assertThat(paths.keySet()).allMatch(path -> path.startsWith("/api/"));
	}

	@Test
	void specOffersBearerTokenLoginForEveryOperation() throws Exception {
		String spec = mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();

		assertThat((String) JsonPath.read(spec, "$.components.securitySchemes.bearerAuth.scheme")).isEqualTo("bearer");
		assertThat((String) JsonPath.read(spec, "$.components.securitySchemes.bearerAuth.bearerFormat")).isEqualTo("JWT");
		assertThat((Object) JsonPath.read(spec, "$.security[0].bearerAuth")).isNotNull();
		assertThat((String) JsonPath.read(spec, "$.paths['/api/v1/goals'].get.responses['401'].$ref"))
			.isEqualTo("#/components/responses/Unauthorized");
	}

	@Test
	void endpointsListTheirMainErrors() throws Exception {
		String spec = mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();

		Map<String, Object> putGoal = JsonPath.read(spec, "$.paths['/api/v1/goals/{id}'].put.responses");
		assertThat(putGoal).containsOnlyKeys("200", "400", "401", "404", "409");
		assertThat((String) JsonPath.read(spec, "$.paths['/api/v1/goals/{id}'].put.summary"))
			.isEqualTo("Replace a goal (send the version you read)");
		// The success response is still documented, with its body, next to the errors.
		assertThat((String) JsonPath.read(spec, "$.paths['/api/v1/goals/{id}'].put.responses['200'].content['*/*'].schema.$ref"))
			.isEqualTo("#/components/schemas/GoalResponse");
		Map<String, Object> createGoal = JsonPath.read(spec, "$.paths['/api/v1/goals'].post.responses");
		assertThat(createGoal).containsOnlyKeys("201", "400", "401");
		assertThat((String) JsonPath.read(spec, "$.paths['/api/v1/goals/{id}'].put.responses['409'].$ref"))
			.isEqualTo("#/components/responses/Conflict");
	}

	@Test
	void swaggerUiOpensWithoutAToken() throws Exception {
		mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
		// The page then loads its settings from here, also without a token.
		mockMvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
	}

	@Test
	void apiCallsStillNeedAToken() throws Exception {
		mockMvc.perform(get("/api/v1/goals")).andExpect(status().isUnauthorized());
	}

}
