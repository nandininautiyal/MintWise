package com.mintwise.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Task A4: the ingest endpoints, on the made-up rule of application-test.properties. */
@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class IngestApiIntegrationTest {

	private static final String INGEST = "/internal/knowledge/ingest/";

	private static final String RUNS = "/internal/knowledge/ingest-runs/";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcClient jdbc;

	@Value("${mintwise.security.dev-jwt-secret}")
	private String devSecret;

	@BeforeEach
	void emptyDatabase() {
		jdbc.sql("TRUNCATE sources, documents, chunks, ingest_runs").update();
	}

	@Test
	void ingestGives202AndTheRunCanBeFollowedToItsEnd() throws Exception {
		String location = mockMvc.perform(post(INGEST + "rule-1").header(HttpHeaders.AUTHORIZATION, internal()))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.runId").isNotEmpty())
			.andReturn()
			.getResponse()
			.getHeader(HttpHeaders.LOCATION);
		assertThat(location).startsWith(RUNS);

		await().untilAsserted(() -> mockMvc.perform(get(location).header(HttpHeaders.AUTHORIZATION, internal()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("SUCCEEDED")));
		mockMvc.perform(get(location).header(HttpHeaders.AUTHORIZATION, internal()))
			.andExpect(jsonPath("$.sourceId").value("rule-1"))
			.andExpect(jsonPath("$.docsTotal").value(1))
			.andExpect(jsonPath("$.docsNew").value(1))
			.andExpect(jsonPath("$.chunksWritten").value(2))
			.andExpect(jsonPath("$.finishedAt").isNotEmpty());
	}

	@Test
	void bothNeedAToken() throws Exception {
		mockMvc.perform(post(INGEST + "rule-1")).andExpect(status().isUnauthorized());
		mockMvc.perform(get(RUNS + UUID.randomUUID())).andExpect(status().isUnauthorized());
	}

	@Test
	void aUserTokenWithoutTheInternalScopeIs403() throws Exception {
		String user = "Bearer " + DevTokens.sign(devSecret, "dev-user-1");

		mockMvc.perform(post(INGEST + "rule-1").header(HttpHeaders.AUTHORIZATION, user)).andExpect(status().isForbidden());
		mockMvc.perform(get(RUNS + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, user))
			.andExpect(status().isForbidden());
	}

	@Test
	void unknownSourceAndUnknownRunAre404() throws Exception {
		mockMvc.perform(post(INGEST + "nothing").header(HttpHeaders.AUTHORIZATION, internal()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		mockMvc.perform(get(RUNS + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, internal()))
			.andExpect(status().isNotFound());
	}

	@Test
	void aSourceWithAnActiveRunIs409() throws Exception {
		jdbc.sql("INSERT INTO sources VALUES ('rule-1', 'Publisher', 'Title', 'https://example.org', 'Free', true)").update();
		jdbc.sql("INSERT INTO ingest_runs (id, source_id, status, requested_at) VALUES (:id, 'rule-1', 'QUEUED', now())")
			.param("id", UUID.randomUUID())
			.update();

		mockMvc.perform(post(INGEST + "rule-1").header(HttpHeaders.AUTHORIZATION, internal()))
			.andExpect(status().isConflict())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("INGEST_ALREADY_ACTIVE"));
	}

	@Test
	void aSourceWeMayNotReuseIs422AndLeavesNoTrace() throws Exception {
		mockMvc.perform(post(INGEST + "not-reusable").header(HttpHeaders.AUTHORIZATION, internal()))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("SOURCE_NOT_REUSABLE"))
			.andExpect(jsonPath("$.detail").value(containsString("written permission")));

		assertThat(jdbc.sql("SELECT count(*) FROM ingest_runs").query(Long.class).single()).isZero();
	}

	private String internal() {
		return "Bearer " + DevTokens.sign(devSecret, "dev-ingest", "internal");
	}

}
