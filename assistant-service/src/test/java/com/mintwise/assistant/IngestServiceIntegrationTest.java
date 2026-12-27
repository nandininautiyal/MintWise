package com.mintwise.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import com.mintwise.assistant.knowledge.domain.CorpusService;
import com.mintwise.assistant.knowledge.domain.IngestAlreadyActiveException;
import com.mintwise.assistant.knowledge.domain.IngestCounts;
import com.mintwise.assistant.knowledge.domain.IngestRun;
import com.mintwise.assistant.knowledge.domain.IngestRun.Status;
import com.mintwise.assistant.knowledge.domain.IngestService;
import com.mintwise.assistant.knowledge.domain.LawTag;
import com.mintwise.assistant.knowledge.domain.LawTag.Law;
import com.mintwise.assistant.knowledge.domain.LegalUnit;
import com.mintwise.assistant.knowledge.domain.Paragraph;
import com.mintwise.assistant.knowledge.domain.ParsedDocument;
import com.mintwise.assistant.knowledge.domain.Source;
import com.mintwise.assistant.knowledge.domain.SourceDocument;
import com.mintwise.llm.LlmClient;
import com.mintwise.llm.ModelNames;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Task A4: what an ingest writes to the database. The corpus is a mock, so a test can change, remove or
 * retag a document between two runs. The model is the real FakeLlmClient, wrapped in a spy so that a test
 * can make it misbehave or check that it was not called.
 */
@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@ActiveProfiles({ "dev", "test" })
class IngestServiceIntegrationTest {

	private static final LawTag CURRENT = new LawTag(Law.ITA_2025, "2026-27");

	private static final SourceDocument A = document("A", "Text of A.", CURRENT);

	private static final SourceDocument B = document("B", "Text of B.", CURRENT);

	@MockitoBean
	private CorpusService corpus;

	@MockitoSpyBean
	private LlmClient llm;

	@Autowired
	private IngestService ingestService;

	@Autowired
	private JdbcClient jdbc;

	@BeforeEach
	void emptyDatabase() {
		jdbc.sql("TRUNCATE sources, documents, chunks, ingest_runs").update();
		sourceHolds("act", A, B);
	}

	@Test
	void firstIngestStoresEverything() {
		IngestRun run = ingest("act");

		assertThat(run.status()).isEqualTo(Status.SUCCEEDED);
		assertThat(run.counts()).isEqualTo(new IngestCounts(2, 2, 0, 0, 0, 2));
		assertThat(run.startedAt()).isNotNull();
		assertThat(run.finishedAt()).isNotNull();
		assertThat(run.error()).isNull();

		Map<String, Object> chunk = jdbc.sql("""
				SELECT d.source_id, d.url, d.title, d.status, c.section_ref, c.heading_path, c.body, c.law,
				       c.tax_year, c.embedding_model, vector_dims(c.embedding) AS dimensions,
				       c.tsv @@ to_tsquery('english', 'text') AS found_by_keyword
				FROM chunks c JOIN documents d ON d.id = c.document_id WHERE d.entry_key = 'A'
				""").query().singleRow();
		assertThat(chunk).containsEntry("source_id", "act")
			.containsEntry("url", "https://example.org/act#page=1")
			.containsEntry("title", "Section A")
			.containsEntry("status", "ACTIVE")
			.containsEntry("body", "Text of A.")
			.containsEntry("law", "ITA_2025")
			.containsEntry("tax_year", "2026-27")
			.containsEntry("embedding_model", "fake-embedding")
			.containsEntry("dimensions", 1024)
			.containsEntry("found_by_keyword", true);
		assertThat((String) chunk.get("heading_path")).startsWith("Act > Section A");
		// Heading path and body are embedded together.
		verify(llm).embedDocuments(List.of(chunk.get("heading_path") + "\nText of A."));
	}

	@Test
	void secondRunChangesNothingAndDoesNotCallTheModel() {
		ingest("act");
		List<UUID> chunksBefore = chunkIds("A", "B");
		clearInvocations(llm);

		IngestRun second = ingest("act");

		assertThat(second.counts()).isEqualTo(new IngestCounts(2, 0, 0, 2, 0, 0));
		assertThat(chunkIds("A", "B")).isEqualTo(chunksBefore);
		verify(llm, never()).embedDocuments(anyList());
	}

	@Test
	void aChangedDocumentReplacesOnlyItsOwnChunks() {
		ingest("act");
		List<UUID> chunksOfA = chunkIds("A");
		List<UUID> chunksOfB = chunkIds("B");
		UUID documentB = documentId("B");
		sourceHolds("act", A, document("B", "New text of B.", CURRENT));

		IngestRun run = ingest("act");

		assertThat(run.counts()).isEqualTo(new IngestCounts(2, 0, 1, 1, 0, 1));
		assertThat(chunkIds("A")).isEqualTo(chunksOfA);
		assertThat(chunkIds("B")).hasSize(1).doesNotContainAnyElementsOf(chunksOfB);
		assertThat(documentId("B")).isEqualTo(documentB);
		assertThat(bodyOf("B")).isEqualTo("New text of B.");
	}

	@Test
	void aCorrectedLawTagIsAChangeAlthoughTheTextIsTheSame() {
		ingest("act");
		sourceHolds("act", A, document("B", "Text of B.", new LawTag(Law.ITA_1961, "2025-26")));

		IngestRun run = ingest("act");

		assertThat(run.counts().docsChanged()).isEqualTo(1);
		assertThat(jdbc.sql("SELECT c.law FROM chunks c JOIN documents d ON d.id = c.document_id WHERE d.entry_key = 'B'")
			.query(String.class)
			.single()).isEqualTo("ITA_1961");
	}

	@Test
	void anotherEmbeddingModelEmbedsEverythingAgain() {
		ingest("act");
		when(llm.modelNames()).thenReturn(new ModelNames("fake-chat", "other-embedding"));

		IngestRun run = ingest("act");

		assertThat(run.counts()).isEqualTo(new IngestCounts(2, 0, 2, 0, 0, 2));
		assertThat(jdbc.sql("SELECT DISTINCT embedding_model FROM chunks").query(String.class).list())
			.containsExactly("other-embedding");
	}

	@Test
	void embedsInBatchesOf16() {
		sourceHolds("act", longDocument(20));

		IngestRun run = ingest("act");

		assertThat(run.counts().chunksWritten()).isEqualTo(20);
		verify(llm).embedDocuments(argThat(texts -> texts != null && texts.size() == 16));
		verify(llm).embedDocuments(argThat(texts -> texts != null && texts.size() == 4));
	}

	@Test
	void aRemovedDocumentIsSupersededAndComesBackWhenItIsListedAgain() {
		ingest("act");
		sourceHolds("act", A);

		assertThat(ingest("act").counts()).isEqualTo(new IngestCounts(1, 0, 0, 1, 1, 0));
		assertThat(statusOf("A")).isEqualTo("ACTIVE");
		assertThat(statusOf("B")).isEqualTo("SUPERSEDED");

		sourceHolds("act", A, B);
		assertThat(ingest("act").counts()).isEqualTo(new IngestCounts(2, 0, 0, 2, 0, 0));
		assertThat(statusOf("B")).isEqualTo("ACTIVE");
	}

	/** B is gone from sources.yaml, but the run fails on the new document C, so B must stay searchable. */
	@Test
	void aFailedRunSupersedesNothing() {
		ingest("act");
		sourceHolds("act", A, document("C", "Text of C.", CURRENT));
		doReturn(List.of(new float[3])).when(llm).embedDocuments(anyList());

		IngestRun run = ingest("act");

		assertThat(run.status()).isEqualTo(Status.FAILED);
		assertThat(run.counts().docsSuperseded()).isZero();
		assertThat(statusOf("B")).isEqualTo("ACTIVE");
	}

	@Test
	void aVectorOfTheWrongSizeFailsTheRunAndKeepsTheOldChunks() {
		ingest("act");
		List<UUID> chunksOfB = chunkIds("B");
		sourceHolds("act", A, document("B", "New text of B.", CURRENT));
		doReturn(List.of(new float[768])).when(llm).embedDocuments(anyList());

		IngestRun run = ingest("act");

		assertThat(run.status()).isEqualTo(Status.FAILED);
		assertThat(run.finishedAt()).isNotNull();
		assertThat(run.error()).contains("B:").contains("768").contains("1024");
		assertThat(chunkIds("B")).isEqualTo(chunksOfB);
		assertThat(bodyOf("B")).isEqualTo("Text of B.");
	}

	/** The transaction: the old chunks are already deleted when the insert fails, and must come back. */
	@Test
	void aDatabaseErrorWhileReplacingRollsBackToTheOldChunks() {
		ingest("act");
		List<UUID> chunksOfB = chunkIds("B");
		sourceHolds("act", A, document("B", "New text of B.", CURRENT));
		float[] notANumber = new float[1024];
		notANumber[0] = Float.NaN;
		doReturn(List.of(notANumber)).when(llm).embedDocuments(anyList());

		IngestRun run = ingest("act");

		assertThat(run.status()).isEqualTo(Status.FAILED);
		assertThat(run.error()).startsWith("Unexpected error");
		assertThat(chunkIds("B")).isEqualTo(chunksOfB);
	}

	@Test
	void afterAFailureTheNextRunSkipsWhatWasFinished() {
		doReturn(List.of(new float[3])).when(llm).embedDocuments(argThat(texts -> texts.getFirst().contains("Text of B.")));
		assertThat(ingest("act").status()).isEqualTo(Status.FAILED);

		reset(llm);
		IngestRun second = ingest("act");

		assertThat(second.status()).isEqualTo(Status.SUCCEEDED);
		assertThat(second.counts()).isEqualTo(new IngestCounts(2, 1, 0, 1, 0, 1));
	}

	@Test
	void aSecondSourceWaitsInTheQueueAndBothCountAsActive() throws Exception {
		sourceHolds("faqs", document("F", "Text of F.", CURRENT));
		CountDownLatch modelMayAnswer = new CountDownLatch(1);
		doAnswer(call -> {
			assertThat(modelMayAnswer.await(30, TimeUnit.SECONDS)).isTrue();
			return call.callRealMethod();
		}).when(llm).embedDocuments(any());
		try {
			UUID running = ingestService.start("act");
			await().until(() -> ingestService.getRun(running).status() == Status.RUNNING);
			UUID queued = ingestService.start("faqs");

			assertThat(ingestService.getRun(queued).status()).isEqualTo(Status.QUEUED);
			assertThat(ingestService.getRun(queued).startedAt()).isNull();
			assertThatThrownBy(() -> ingestService.start("act")).isInstanceOf(IngestAlreadyActiveException.class);
			assertThatThrownBy(() -> ingestService.start("faqs")).isInstanceOf(IngestAlreadyActiveException.class);

			modelMayAnswer.countDown();
			assertThat(waitFor(running).status()).isEqualTo(Status.SUCCEEDED);
			assertThat(waitFor(queued).status()).isEqualTo(Status.SUCCEEDED);
		}
		finally {
			modelMayAnswer.countDown();
		}
	}

	@Test
	void runsLeftByAStoppedAppAreFailedSoTheSourceCanBeIngestedAgain() {
		UUID queued = leftoverRun("act", "QUEUED");
		UUID running = leftoverRun("faqs", "RUNNING");

		ingestService.failLeftoverRuns();

		assertThat(ingestService.getRun(queued).status()).isEqualTo(Status.FAILED);
		assertThat(ingestService.getRun(running).status()).isEqualTo(Status.FAILED);
		assertThat(ingestService.getRun(running).error()).contains("app stopped");
		assertThat(ingest("act").status()).isEqualTo(Status.SUCCEEDED);
	}

	private IngestRun ingest(String sourceId) {
		return waitFor(ingestService.start(sourceId));
	}

	private IngestRun waitFor(UUID runId) {
		return await().atMost(Duration.ofSeconds(30))
			.until(() -> ingestService.getRun(runId), run -> run.finishedAt() != null);
	}

	private void sourceHolds(String sourceId, SourceDocument... documents) {
		when(corpus.source(sourceId)).thenReturn(Optional.of(source(sourceId)));
		when(corpus.documents(sourceId)).thenReturn(List.of(documents));
	}

	private UUID leftoverRun(String sourceId, String status) {
		jdbc.sql("INSERT INTO sources VALUES (:id, 'Publisher', 'Title', 'https://example.org', 'Free', true)")
			.param("id", sourceId)
			.update();
		UUID id = UUID.randomUUID();
		jdbc.sql("INSERT INTO ingest_runs (id, source_id, status, requested_at) VALUES (:id, :source, :status, now())")
			.param("id", id)
			.param("source", sourceId)
			.param("status", status)
			.update();
		return id;
	}

	private List<UUID> chunkIds(String... entryKeys) {
		return jdbc.sql("""
				SELECT c.id FROM chunks c JOIN documents d ON d.id = c.document_id
				WHERE d.entry_key IN (:keys) ORDER BY c.id
				""").param("keys", List.of(entryKeys)).query(UUID.class).list();
	}

	private String bodyOf(String entryKey) {
		return jdbc.sql("SELECT c.body FROM chunks c JOIN documents d ON d.id = c.document_id WHERE d.entry_key = :key")
			.param("key", entryKey)
			.query(String.class)
			.single();
	}

	private UUID documentId(String entryKey) {
		return jdbc.sql("SELECT id FROM documents WHERE entry_key = :key").param("key", entryKey).query(UUID.class).single();
	}

	private String statusOf(String entryKey) {
		return jdbc.sql("SELECT status FROM documents WHERE entry_key = :key")
			.param("key", entryKey)
			.query(String.class)
			.single();
	}

	private static Source source(String id) {
		return new Source(id, "Publisher", "Title", "https://example.org/" + id, "Free to reuse", true);
	}

	private static SourceDocument document(String key, String text, LawTag tag) {
		return document(key, List.of(new LegalUnit("", List.of(Paragraph.text(text)), tag)));
	}

	/** Units of about 200 words are too long to be merged, so each becomes one chunk. */
	private static SourceDocument longDocument(int units) {
		return document("LONG", IntStream.rangeClosed(1, units)
			.mapToObj(n -> new LegalUnit("(" + n + ")", List.of(Paragraph.text("word ".repeat(200).strip())), CURRENT))
			.toList());
	}

	private static SourceDocument document(String key, List<LegalUnit> units) {
		String title = "Section " + key;
		return new SourceDocument(key, title, "https://example.org/act#page=1", CURRENT, LocalDate.of(2026, 12, 26),
				new ParsedDocument(key, title, "Act > " + title, units));
	}

}
