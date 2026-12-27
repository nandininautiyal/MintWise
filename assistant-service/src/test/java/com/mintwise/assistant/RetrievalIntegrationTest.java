package com.mintwise.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.mintwise.assistant.retrieval.domain.HybridRetriever;
import com.mintwise.assistant.retrieval.domain.KeywordMatching;
import com.mintwise.assistant.retrieval.domain.Retrieval;
import com.mintwise.assistant.retrieval.domain.RetrievedChunk;
import com.mintwise.llm.LlmClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Task A6: the search SQL on a real Postgres. FakeLlmClient gives the same text the same vector, so a
 * question that is exactly a chunk's text has a similarity of 1 to it.
 */
@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class RetrievalIntegrationTest {

	private static final String TEXT = "Rebate for small incomes";

	@Autowired
	private HybridRetriever retriever;

	@Autowired
	private LlmClient llm;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private TransactionTemplate transaction;

	@BeforeEach
	void emptyDatabase() {
		jdbc.sql("TRUNCATE sources, documents, chunks, ingest_runs").update();
	}

	@Test
	void findsAChunkInBothSearches() {
		store("GOOD", "Section 156(1)", TEXT);
		store("OTHER", "Section 20(1)", "Annual value of a house");

		Retrieval found = retriever.retrieve(TEXT);

		assertThat(found.vector()).hasSize(2);
		assertThat(found.topSimilarity()).isGreaterThan(0.999);
		assertThat(keys(found.keyword())).containsExactly("GOOD");
		assertThat(keys(found.fused())).containsExactly("GOOD", "OTHER");
		assertThat(found.inTopOfBoth()).isTrue();
		RetrievedChunk best = found.fused().getFirst();
		assertThat(best.sectionRef()).isEqualTo("Section 156(1)");
		assertThat(best.body()).isEqualTo(TEXT);
		assertThat(best.url()).isEqualTo("https://example.org/GOOD");
		assertThat(best.tokenCount()).isEqualTo(10);
	}

	/** Each row differs from a chunk that is found in one column only, so that filter alone keeps it out. */
	@ParameterizedTest(name = "{0}")
	@CsvSource(textBlock = """
			1961 Act,              ACTIVE,      ITA_1961,  2026-27,  fake-embedding,  true
			earlier tax year,      ACTIVE,      ITA_2025,  2025-26,  fake-embedding,  true
			no tax year,           ACTIVE,      ITA_2025,  ,         fake-embedding,  true
			superseded document,   SUPERSEDED,  ITA_2025,  2026-27,  fake-embedding,  true
			other embedding model, ACTIVE,      ITA_2025,  2026-27,  other-model,     true
			reuse not allowed,     ACTIVE,      ITA_2025,  2026-27,  fake-embedding,  false
			""")
	void neitherSearchReturnsWhatTheFiltersExclude(String name, String status, String law, String taxYear, String model,
			boolean reuseAllowed) {
		store("GOOD", "Section 156(1)", TEXT);
		store("EXCLUDED", "Section 156(2)", TEXT, status, law, taxYear, model, reuseAllowed);

		// Named too, so that the search for a section's chunks is checked as well.
		Retrieval found = retriever.retrieve(TEXT + " section 156");

		assertThat(keys(found.vectorChunks())).containsExactly("GOOD");
		assertThat(keys(found.keyword())).containsExactly("GOOD");
	}

	@Test
	void aNamedSectionComesFirstAndOnlyThatExactNumber() {
		store("S20", "Section 20(1)", "Rent of a house, and more about rent of a house");
		store("S202-1", "Section 202(1)", "Rates");
		store("S202-2", "Section 202(2) to (3)", "Conditions");
		store("S2025", "Section 2025", "Something else");

		List<RetrievedChunk> found = retriever.searchKeywords("Does section 202 cover rent of a house?",
				KeywordMatching.ANY_WORD);

		assertThat(keys(found)).startsWith("S202-1", "S202-2").contains("S20").doesNotContain("S2025");
	}

	@Test
	void anyWordFindsWhatAllWordsMisses() {
		store("GOOD", "Section 156(1)", TEXT);
		String question = "Is there a rebate for my salary?";

		assertThat(keys(retriever.searchKeywords(question, KeywordMatching.ANY_WORD))).containsExactly("GOOD");
		assertThat(retriever.searchKeywords(question, KeywordMatching.ALL_WORDS)).isEmpty();
	}

	@Test
	void eachSearchReturnsAtMostTwenty() {
		for (int i = 0; i < 25; i++) {
			store("DOC-" + i, "Section " + (i + 1), TEXT + " " + i);
		}

		Retrieval found = retriever.retrieve(TEXT);

		assertThat(found.vector()).hasSize(20);
		assertThat(found.keyword()).hasSize(20);
		assertThat(found.fused()).hasSize(8);
	}

	/**
	 * The index looks at 40 neighbours and filters afterwards. Here the 60 nearest are all excluded. Their
	 * vectors differ a little, because the index counts equal vectors as one neighbour. The tiny
	 * table would normally be read without the index, so the test forbids that, and first shows that the
	 * index alone really finds too little.
	 */
	@Test
	void theIndexKeepsLookingWhenTheNearestChunksAreExcluded() {
		for (int i = 0; i < 60; i++) {
			store("OLD-" + i, "Section 156(1)", TEXT, "ACTIVE", "ITA_1961", "2025-26", "fake-embedding", true,
					near(TEXT, "noise " + i));
		}
		for (int i = 0; i < 5; i++) {
			store("GOOD-" + i, "Section 1", "Something else " + i);
		}

		transaction.executeWithoutResult(status -> {
			jdbc.sql("SET LOCAL enable_seqscan = off").update();
			jdbc.sql("SET LOCAL enable_sort = off").update();
			jdbc.sql("SET LOCAL hnsw.iterative_scan = off").update();
			assertThat(jdbc.sql("""
					SELECT id FROM chunks WHERE law = 'ITA_2025'
					ORDER BY embedding <=> CAST(:question AS vector) LIMIT 20
					""").param("question", Arrays.toString(llm.embedQuery(TEXT))).query(UUID.class).list())
				.hasSizeLessThan(5);

			assertThat(retriever.retrieve(TEXT).vector()).hasSize(5);
		});
	}

	@Test
	void nothingStoredGivesEmptyResultsNotAnError() {
		Retrieval found = retriever.retrieve("?!");

		assertThat(found.fused()).isEmpty();
		assertThat(found.topSimilarity()).isZero();
		assertThat(found.inTopOfBoth()).isFalse();
	}

	private static List<String> keys(List<RetrievedChunk> chunks) {
		return chunks.stream().map(RetrievedChunk::entryKey).toList();
	}

	private void store(String key, String sectionRef, String body) {
		store(key, sectionRef, body, "ACTIVE", "ITA_2025", "2026-27", llm.modelNames().embeddingModel(), true);
	}

	/** One source and one document per chunk. */
	private void store(String key, String sectionRef, String body, String status, String law, String taxYear,
			String model, boolean reuseAllowed) {
		store(key, sectionRef, body, status, law, taxYear, model, reuseAllowed, llm.embedQuery(body));
	}

	/** A vector between those of the two texts, so much closer to the first text than an unrelated one is. */
	private float[] near(String text, String noise) {
		float[] vector = llm.embedQuery(text);
		float[] other = llm.embedQuery(noise);
		for (int i = 0; i < vector.length; i++) {
			vector[i] += other[i];
		}
		return vector;
	}

	private void store(String key, String sectionRef, String body, String status, String law, String taxYear,
			String model, boolean reuseAllowed, float[] embedding) {
		UUID documentId = UUID.randomUUID();
		jdbc.sql("INSERT INTO sources VALUES (:key, 'Test', 'Test', 'https://example.org', 'Test', :reuseAllowed)")
			.param("key", key)
			.param("reuseAllowed", reuseAllowed)
			.update();
		// The document itself always has the current law and year: search must look at the chunk's.
		jdbc.sql("""
				INSERT INTO documents (id, source_id, entry_key, url, title, law, tax_year, content_hash,
				                       downloaded_at, status)
				VALUES (:id, :key, :key, 'https://example.org/' || :key, 'Test', 'ITA_2025', '2026-27', 'hash',
				        '2026-12-26', :status)
				""").param("id", documentId).param("key", key).param("status", status).update();
		jdbc.sql("""
				INSERT INTO chunks (id, document_id, ordinal, section_ref, heading_path, body, law, tax_year,
				                    token_count, embedding, embedding_model)
				VALUES (:id, :documentId, 0, :sectionRef, 'Act', :body, :law, :taxYear, 10,
				        CAST(:embedding AS vector), :model)
				""")
			.param("id", UUID.randomUUID())
			.param("documentId", documentId)
			.param("sectionRef", sectionRef)
			.param("body", body)
			.param("law", law)
			.param("taxYear", taxYear)
			.param("embedding", Arrays.toString(embedding))
			.param("model", model)
			.update();
	}

}
