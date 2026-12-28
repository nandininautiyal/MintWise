package com.mintwise.assistant.knowledge.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mintwise.assistant.knowledge.infra.DocumentRepository;
import com.mintwise.assistant.knowledge.infra.DocumentRepository.StoredDocument;
import com.mintwise.assistant.knowledge.infra.IngestRunRepository;
import com.mintwise.assistant.knowledge.infra.SourceRepository;
import com.mintwise.common.error.ApiException;
import com.mintwise.common.error.NotFoundException;
import com.mintwise.llm.LlmClient;
import com.mintwise.llm.ModelUnavailableException;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores a source's documents and chunks, with embeddings (docs/lld-assistant.md, Section 5).
 * <p>
 * A run works in the background, on a single thread: embedding keeps the CPU busy, so two runs at once
 * would only slow each other down. Each document is saved in its own short transaction. If a run fails,
 * the documents it finished stay, and the next run skips them because their hash hasn't changed.
 */
@Service
public class IngestService {

	/** The size of chunks.embedding in V1__knowledge.sql. */
	static final int DIMENSIONS = 1024;

	static final int EMBEDDING_BATCH = 16;

	private static final Logger log = LoggerFactory.getLogger(IngestService.class);

	private final CorpusService corpus;

	private final LlmClient llm;

	private final SourceRepository sources;

	private final DocumentRepository documents;

	private final IngestRunRepository runs;

	private final TransactionTemplate transaction;

	private final TaskExecutor executor;

	private final Chunker chunker;

	public IngestService(CorpusService corpus, Chunker chunker, LlmClient llm, SourceRepository sources,
			DocumentRepository documents, IngestRunRepository runs, TransactionTemplate transaction,
			@Qualifier("ingestExecutor") TaskExecutor executor) {
		this.corpus = corpus;
		this.chunker = chunker;
		this.llm = llm;
		this.sources = sources;
		this.documents = documents;
		this.runs = runs;
		this.transaction = transaction;
		this.executor = executor;
	}

	/**
	 * A run lives in this app's memory, so a queued or running one left in the database belongs to an app
	 * that has stopped. Without this, its source would be "already active" for ever. {@code @PostConstruct}
	 * runs before the web server accepts requests, so it can't touch a new run. Assumes one running copy
	 * of the app.
	 */
	@PostConstruct
	public void failLeftoverRuns() {
		int failed = runs.failActive("The app stopped before this run finished. Start it again.");
		if (failed > 0) {
			log.warn("Marked {} unfinished ingest run(s) as FAILED", failed);
		}
	}

	/** Checks the source, records a queued run and returns its id at once; the work happens later. */
	public UUID start(String sourceId) {
		Source source = corpus.source(sourceId)
			.orElseThrow(() -> new NotFoundException("There is no source with this id in sources.yaml"));
		if (!source.reuseAllowed()) {
			throw new SourceNotReusableException(source);
		}
		sources.save(source);
		UUID runId = UUID.randomUUID();
		if (!runs.createQueued(runId, sourceId)) {
			throw new IngestAlreadyActiveException(sourceId);
		}
		executor.execute(() -> runInBackground(runId, sourceId));
		return runId;
	}

	public IngestRun getRun(UUID runId) {
		return runs.find(runId).orElseThrow(() -> new NotFoundException("There is no ingest run with this id"));
	}

	/** Runs on the ingest thread. Nobody is waiting for an exception here, so it ends up in the run. */
	private void runInBackground(UUID runId, String sourceId) {
		try {
			runs.markRunning(runId);
			log.info("Ingest {} of {} started", runId, sourceId);
			ingest(runId, sourceId);
			log.info("Ingest {} of {} succeeded", runId, sourceId);
		}
		catch (IngestException | ApiException | ModelUnavailableException ex) {
			// Expected problems. Their messages are written for people and hold no document text.
			log.warn("Ingest {} of {} failed: {}", runId, sourceId, ex.getMessage());
			runs.markFailed(runId, ex.getMessage());
		}
		catch (RuntimeException ex) {
			log.error("Ingest {} of {} failed", runId, sourceId, ex);
			runs.markFailed(runId, "Unexpected error. The log has the details, under this run's id.");
		}
	}

	private void ingest(UUID runId, String sourceId) {
		String embeddingModel = llm.modelNames().embeddingModel();
		List<SourceDocument> current = corpus.documents(sourceId);
		IngestCounts counts = IngestCounts.startingWith(current.size());
		runs.updateCounts(runId, counts);

		for (SourceDocument document : current) {
			List<Chunk> chunks = chunker.chunk(document.text());
			String hash = ContentHash.of(chunks);
			Optional<StoredDocument> stored = documents.find(sourceId, document.entryKey(), embeddingModel);

			if (stored.isPresent() && stored.get().isUpToDate(hash)) {
				// The chunks stay as they are. Title, link and download date may still have changed.
				documents.update(stored.get().id(), document, hash);
				counts = counts.plusUnchanged();
			}
			else {
				// Slow, so it happens before the transaction: none stays open while the model works.
				List<float[]> embeddings = embed(document.entryKey(), chunks);
				transaction.executeWithoutResult(
						status -> store(sourceId, document, hash, stored, chunks, embeddings, embeddingModel));
				counts = stored.isPresent() ? counts.plusChanged(chunks.size()) : counts.plusNew(chunks.size());
			}
			runs.updateCounts(runId, counts);
		}
		finish(runId, sourceId, current, counts);
	}

	/** New chunks replace the old ones. All or nothing, because it runs in one transaction. */
	private void store(String sourceId, SourceDocument document, String hash, Optional<StoredDocument> stored,
			List<Chunk> chunks, List<float[]> embeddings, String embeddingModel) {
		UUID documentId;
		if (stored.isPresent()) {
			documentId = stored.get().id();
			documents.update(documentId, document, hash);
			documents.deleteChunks(documentId);
		}
		else {
			documentId = documents.insert(sourceId, document, hash);
		}
		for (int i = 0; i < chunks.size(); i++) {
			documents.insertChunk(documentId, chunks.get(i), embeddings.get(i), embeddingModel);
		}
	}

	/**
	 * Only a run that got this far has seen every document, so only now is a missing one really gone from
	 * sources.yaml. In one transaction with the run's success: a failed run never supersedes anything.
	 */
	private void finish(UUID runId, String sourceId, List<SourceDocument> current, IngestCounts counts) {
		Set<String> currentKeys = new HashSet<>(current.stream().map(SourceDocument::entryKey).toList());
		transaction.executeWithoutResult(status -> {
			List<String> gone = documents.activeEntryKeys(sourceId)
				.stream()
				.filter(key -> !currentKeys.contains(key))
				.toList();
			gone.forEach(key -> documents.markSuperseded(sourceId, key));
			runs.updateCounts(runId, counts.withSuperseded(gone.size()));
			runs.markSucceeded(runId);
		});
	}

	private List<float[]> embed(String entryKey, List<Chunk> chunks) {
		List<float[]> embeddings = new ArrayList<>();
		for (int from = 0; from < chunks.size(); from += EMBEDDING_BATCH) {
			List<Chunk> batch = chunks.subList(from, Math.min(from + EMBEDDING_BATCH, chunks.size()));
			List<float[]> vectors = llm.embedDocuments(batch.stream().map(Chunk::textToEmbed).toList());
			checkVectors(entryKey, batch.size(), vectors);
			embeddings.addAll(vectors);
		}
		return embeddings;
	}

	private static void checkVectors(String entryKey, int expected, List<float[]> vectors) {
		if (vectors.size() != expected) {
			throw new IngestException(
					entryKey + ": the embedding model returned " + vectors.size() + " vectors for " + expected + " chunks");
		}
		for (float[] vector : vectors) {
			if (vector.length != DIMENSIONS) {
				throw new IngestException(entryKey + ": the embedding model returned a vector of " + vector.length
						+ " numbers, but the database stores " + DIMENSIONS + ". Check the configured embedding model.");
			}
		}
	}

}
