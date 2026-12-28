package com.mintwise.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import com.mintwise.assistant.knowledge.domain.IngestRun.Status;
import com.mintwise.assistant.knowledge.domain.IngestService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Task A6: /dev/eval/retrieval, on the made-up rule and the small golden set of the tests. */
@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class DevEvaluationIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private IngestService ingestService;

	@Autowired
	private JdbcClient jdbc;

	@Value("${mintwise.security.dev-jwt-secret}")
	private String devSecret;

	@BeforeEach
	void emptyDatabase() {
		jdbc.sql("TRUNCATE sources, documents, chunks, ingest_runs, eval_runs").update();
	}

	@Test
	void reportsAndSavesARun() throws Exception {
		UUID ingest = ingestService.start("rule-1");
		await().until(() -> ingestService.getRun(ingest).status() == Status.SUCCEEDED);

		mockMvc.perform(post("/dev/eval/retrieval").header(HttpHeaders.AUTHORIZATION, bearer()))
			.andExpect(status().isOk())
			.andExpect(content().contentType("text/markdown;charset=UTF-8"))
			// The entry without a question is left out.
			.andExpect(content().string(containsString("1 answerable, 0 unanswerable, 1 out of scope")))
			.andExpect(content().string(containsString("| Vector only | 100.0% | 100.0% | 1.00 | 100.0% | 100.0% |")))
			.andExpect(content().string(containsString("| Keyword only (all words) | 0.0% | 0.0% | 0.00 | 0.0% | 0.0% |")))
			.andExpect(content().string(containsString("Verified answerable questions only (0)\n\nNone")))
			.andExpect(content().string(containsString("2. among those, the most correct refusals\n")));

		Map<String, Object> run = jdbc.sql("""
				SELECT git_sha, (config->>'chunkMaxTokens')::int AS max_tokens, (config->>'searchedChunks')::int AS searched,
				       config->>'embeddingModel' AS model,
				       (metrics->'all'->'HYBRID_ANY_WORD'->>'recallAt4')::float AS recall,
				       jsonb_array_length(per_question) AS questions
				FROM eval_runs
				""").query().singleRow();
		assertThat(run).containsEntry("model", "fake-embedding").containsEntry("recall", 1.0).containsEntry("questions", 2)
			.containsEntry("max_tokens", 500)
			// Rule 1(2) is tagged as 1961 Act, so only 1(1) is searched.
			.containsEntry("searched", 1);
		assertThat((String) run.get("git_sha")).matches("[0-9a-f]{40}(-dirty)?|unknown");
	}

	@Test
	void needsAToken() throws Exception {
		mockMvc.perform(post("/dev/eval/retrieval")).andExpect(status().isUnauthorized());
	}

	private String bearer() {
		return "Bearer " + DevTokens.sign(devSecret, "dev-user-1");
	}

}
