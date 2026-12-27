package com.mintwise.assistant.knowledge.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import com.mintwise.assistant.knowledge.domain.IngestCounts;
import com.mintwise.assistant.knowledge.domain.IngestRun;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The {@code ingest_runs} table. */
@Repository
public class IngestRunRepository {

	private final JdbcClient jdbc;

	public IngestRunRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @return false if the source already has a queued or running run. The unique index
	 *         ingest_runs_one_active decides, so two requests at the same moment can't both succeed.
	 */
	public boolean createQueued(UUID id, String sourceId) {
		try {
			jdbc.sql("INSERT INTO ingest_runs (id, source_id, status, requested_at) VALUES (:id, :sourceId, 'QUEUED', now())")
				.param("id", id)
				.param("sourceId", sourceId)
				.update();
			return true;
		}
		catch (DuplicateKeyException ex) {
			return false;
		}
	}

	public void markRunning(UUID id) {
		jdbc.sql("UPDATE ingest_runs SET status = 'RUNNING', started_at = now() WHERE id = :id").param("id", id).update();
	}

	public void updateCounts(UUID id, IngestCounts counts) {
		jdbc.sql("""
				UPDATE ingest_runs
				SET docs_total = :total, docs_new = :new, docs_changed = :changed, docs_unchanged = :unchanged,
				    docs_superseded = :superseded, chunks_written = :chunks
				WHERE id = :id
				""")
			.param("id", id)
			.param("total", counts.docsTotal())
			.param("new", counts.docsNew())
			.param("changed", counts.docsChanged())
			.param("unchanged", counts.docsUnchanged())
			.param("superseded", counts.docsSuperseded())
			.param("chunks", counts.chunksWritten())
			.update();
	}

	public void markSucceeded(UUID id) {
		jdbc.sql("UPDATE ingest_runs SET status = 'SUCCEEDED', finished_at = now() WHERE id = :id")
			.param("id", id)
			.update();
	}

	public void markFailed(UUID id, String error) {
		jdbc.sql("UPDATE ingest_runs SET status = 'FAILED', finished_at = now(), error = :error WHERE id = :id")
			.param("id", id)
			.param("error", error)
			.update();
	}

	/** @return how many queued or running runs were marked as failed */
	public int failActive(String error) {
		return jdbc.sql("""
				UPDATE ingest_runs SET status = 'FAILED', finished_at = now(), error = :error
				WHERE status IN ('QUEUED','RUNNING')
				""").param("error", error).update();
	}

	public Optional<IngestRun> find(UUID id) {
		return jdbc.sql("SELECT * FROM ingest_runs WHERE id = :id")
			.param("id", id)
			.query((row, number) -> toIngestRun(row))
			.optional();
	}

	private static IngestRun toIngestRun(ResultSet row) throws SQLException {
		IngestCounts counts = new IngestCounts(row.getObject("docs_total", Integer.class), row.getInt("docs_new"),
				row.getInt("docs_changed"), row.getInt("docs_unchanged"), row.getInt("docs_superseded"),
				row.getInt("chunks_written"));
		return new IngestRun(row.getObject("id", UUID.class), row.getString("source_id"),
				IngestRun.Status.valueOf(row.getString("status")), instant(row, "requested_at"),
				instant(row, "started_at"), instant(row, "finished_at"), counts, row.getString("error"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		OffsetDateTime time = row.getObject(column, OffsetDateTime.class);
		return (time != null) ? time.toInstant() : null;
	}

}
