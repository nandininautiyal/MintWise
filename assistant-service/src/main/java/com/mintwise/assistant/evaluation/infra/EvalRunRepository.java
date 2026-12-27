package com.mintwise.assistant.evaluation.infra;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mintwise.assistant.evaluation.domain.QuestionResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** The {@code eval_runs} table. It holds golden question ids and numbers, never a user's question. */
@Repository
public class EvalRunRepository {

	private final JdbcClient jdbc;

	private final JsonMapper json;

	public EvalRunRepository(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	public void save(UUID id, String gitCommit, Map<String, Object> config, Map<String, Object> metrics,
			List<QuestionResult> perQuestion) {
		jdbc.sql("""
				INSERT INTO eval_runs (id, created_at, git_sha, config, metrics, per_question)
				VALUES (:id, now(), :gitCommit, CAST(:config AS jsonb), CAST(:metrics AS jsonb),
				        CAST(:perQuestion AS jsonb))
				""")
			.param("id", id)
			.param("gitCommit", gitCommit)
			.param("config", json.writeValueAsString(config))
			.param("metrics", json.writeValueAsString(metrics))
			.param("perQuestion", json.writeValueAsString(perQuestion))
			.update();
	}

}
