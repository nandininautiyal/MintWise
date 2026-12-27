package com.mintwise.assistant.knowledge.api;

import java.net.URI;
import java.util.UUID;

import com.mintwise.assistant.knowledge.domain.IngestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Starts and watches ingests. SecurityConfig lets only tokens with the "internal" scope reach /internal/**. */
@RestController
@RequestMapping("/internal/knowledge")
class IngestController {

	private final IngestService ingestService;

	IngestController(IngestService ingestService) {
		this.ingestService = ingestService;
	}

	record IngestStartedResponse(UUID runId) {
	}

	/** 202 Accepted: the work has been queued, not done. The Location header says where to follow it. */
	@PostMapping("/ingest/{sourceId}")
	ResponseEntity<IngestStartedResponse> start(@PathVariable String sourceId) {
		UUID runId = ingestService.start(sourceId);
		return ResponseEntity.accepted()
			.location(URI.create("/internal/knowledge/ingest-runs/" + runId))
			.body(new IngestStartedResponse(runId));
	}

	@GetMapping("/ingest-runs/{runId}")
	IngestRunResponse run(@PathVariable UUID runId) {
		return IngestRunResponse.from(ingestService.getRun(runId));
	}

}
