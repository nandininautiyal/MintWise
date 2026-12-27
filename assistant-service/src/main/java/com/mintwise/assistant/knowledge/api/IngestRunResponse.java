package com.mintwise.assistant.knowledge.api;

import java.time.Instant;
import java.util.UUID;

import com.mintwise.assistant.knowledge.domain.IngestCounts;
import com.mintwise.assistant.knowledge.domain.IngestRun;

/**
 * Status and counts of one run. While it runs, new + changed + unchanged documents out of
 * {@code docsTotal} shows the progress.
 */
public record IngestRunResponse(UUID runId, String sourceId, IngestRun.Status status, Instant requestedAt,
		Instant startedAt, Instant finishedAt, Integer docsTotal, int docsNew, int docsChanged, int docsUnchanged,
		int docsSuperseded, int chunksWritten, String error) {

	static IngestRunResponse from(IngestRun run) {
		IngestCounts counts = run.counts();
		return new IngestRunResponse(run.id(), run.sourceId(), run.status(), run.requestedAt(), run.startedAt(),
				run.finishedAt(), counts.docsTotal(), counts.docsNew(), counts.docsChanged(), counts.docsUnchanged(),
				counts.docsSuperseded(), counts.chunksWritten(), run.error());
	}

}
