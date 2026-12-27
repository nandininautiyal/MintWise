package com.mintwise.assistant.knowledge.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One ingest of one source.
 *
 * @param startedAt null while the run is queued
 * @param error why it failed; null otherwise
 */
public record IngestRun(UUID id, String sourceId, Status status, Instant requestedAt, Instant startedAt,
		Instant finishedAt, IngestCounts counts, String error) {

	public enum Status {
		/** Waiting for the ingest thread, which works on one source at a time. */
		QUEUED,
		RUNNING,
		SUCCEEDED,
		FAILED
	}

}
