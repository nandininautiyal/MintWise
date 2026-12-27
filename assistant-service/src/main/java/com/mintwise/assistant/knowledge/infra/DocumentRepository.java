package com.mintwise.assistant.knowledge.infra;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mintwise.assistant.knowledge.domain.Chunk;
import com.mintwise.assistant.knowledge.domain.SourceDocument;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The {@code documents} and {@code chunks} tables. The caller decides what belongs in one transaction. */
@Repository
public class DocumentRepository {

	/**
	 * @param otherModel true if some of its chunks were embedded by a different model than the current one
	 */
	public record StoredDocument(UUID id, String contentHash, boolean otherModel) {

		public boolean isUpToDate(String currentHash) {
			return contentHash.equals(currentHash) && !otherModel;
		}

	}

	private final JdbcClient jdbc;

	public DocumentRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Optional<StoredDocument> find(String sourceId, String entryKey, String embeddingModel) {
		return jdbc.sql("""
				SELECT d.id, d.content_hash,
				       EXISTS (SELECT 1 FROM chunks c
				               WHERE c.document_id = d.id AND c.embedding_model <> :embeddingModel) AS other_model
				FROM documents d
				WHERE d.source_id = :sourceId AND d.entry_key = :entryKey
				""")
			.param("sourceId", sourceId)
			.param("entryKey", entryKey)
			.param("embeddingModel", embeddingModel)
			.query((row, number) -> new StoredDocument(row.getObject("id", UUID.class), row.getString("content_hash"),
					row.getBoolean("other_model")))
			.optional();
	}

	public UUID insert(String sourceId, SourceDocument document, String contentHash) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				INSERT INTO documents (id, source_id, entry_key, url, title, law, tax_year, content_hash,
				                       downloaded_at, status)
				VALUES (:id, :sourceId, :entryKey, :url, :title, :law, :taxYear, :contentHash, :downloadedAt, 'ACTIVE')
				""")
			.param("id", id)
			.param("sourceId", sourceId)
			.param("entryKey", document.entryKey())
			.param("url", document.url())
			.param("title", document.title())
			.param("law", document.lawTag().law().name())
			.param("taxYear", document.lawTag().taxYear())
			.param("contentHash", contentHash)
			.param("downloadedAt", document.downloadedOn())
			.update();
		return id;
	}

	/** Everything except the chunks. Also makes a superseded document active again: it is back in sources.yaml. */
	public void update(UUID id, SourceDocument document, String contentHash) {
		jdbc.sql("""
				UPDATE documents
				SET url = :url, title = :title, law = :law, tax_year = :taxYear, content_hash = :contentHash,
				    downloaded_at = :downloadedAt, status = 'ACTIVE'
				WHERE id = :id
				""")
			.param("id", id)
			.param("url", document.url())
			.param("title", document.title())
			.param("law", document.lawTag().law().name())
			.param("taxYear", document.lawTag().taxYear())
			.param("contentHash", contentHash)
			.param("downloadedAt", document.downloadedOn())
			.update();
	}

	public void deleteChunks(UUID documentId) {
		jdbc.sql("DELETE FROM chunks WHERE document_id = :documentId").param("documentId", documentId).update();
	}

	public void insertChunk(UUID documentId, Chunk chunk, float[] embedding, String embeddingModel) {
		// pgvector reads a vector from text such as "[0.1, -0.2]", which is what Arrays.toString writes.
		jdbc.sql("""
				INSERT INTO chunks (id, document_id, ordinal, section_ref, heading_path, body, law, tax_year,
				                    token_count, embedding, embedding_model)
				VALUES (:id, :documentId, :ordinal, :sectionRef, :headingPath, :body, :law, :taxYear,
				        :tokenCount, CAST(:embedding AS vector), :embeddingModel)
				""")
			.param("id", UUID.randomUUID())
			.param("documentId", documentId)
			.param("ordinal", chunk.ordinal())
			.param("sectionRef", chunk.sectionRef())
			.param("headingPath", chunk.headingPath())
			.param("body", chunk.body())
			.param("law", chunk.lawTag().law().name())
			.param("taxYear", chunk.lawTag().taxYear())
			.param("tokenCount", chunk.tokenCount())
			.param("embedding", Arrays.toString(embedding))
			.param("embeddingModel", embeddingModel)
			.update();
	}

	public List<String> activeEntryKeys(String sourceId) {
		return jdbc.sql("SELECT entry_key FROM documents WHERE source_id = :sourceId AND status = 'ACTIVE'")
			.param("sourceId", sourceId)
			.query(String.class)
			.list();
	}

	/** Search ignores superseded documents. The row and its chunks stay. */
	public void markSuperseded(String sourceId, String entryKey) {
		jdbc.sql("UPDATE documents SET status = 'SUPERSEDED' WHERE source_id = :sourceId AND entry_key = :entryKey")
			.param("sourceId", sourceId)
			.param("entryKey", entryKey)
			.update();
	}

}
