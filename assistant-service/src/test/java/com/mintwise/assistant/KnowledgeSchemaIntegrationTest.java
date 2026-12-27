package com.mintwise.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/** Task A4: V1__knowledge.sql created the indexes that search and the ingest depend on. */
@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class KnowledgeSchemaIntegrationTest {

	@Autowired
	private JdbcClient jdbc;

	@Test
	void vectorsHaveAnHnswIndexForCosineDistance() {
		assertThat(definitionOf("chunks_embedding_hnsw")).contains("USING hnsw (embedding vector_cosine_ops)");
	}

	@Test
	void keywordsHaveAGinIndex() {
		assertThat(definitionOf("chunks_tsv_gin")).contains("USING gin (tsv)");
	}

	@Test
	void oneActiveRunPerSourceCoversQueuedAndRunning() {
		assertThat(definitionOf("ingest_runs_one_active")).startsWith("CREATE UNIQUE INDEX")
			.contains("(source_id)")
			.contains("QUEUED")
			.contains("RUNNING");
	}

	private String definitionOf(String index) {
		return jdbc.sql("SELECT indexdef FROM pg_indexes WHERE indexname = :index")
			.param("index", index)
			.query(String.class)
			.single();
	}

}
