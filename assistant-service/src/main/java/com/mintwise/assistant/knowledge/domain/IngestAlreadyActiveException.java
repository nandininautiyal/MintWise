package com.mintwise.assistant.knowledge.domain;

import com.mintwise.common.error.ApiException;
import org.springframework.http.HttpStatus;

/** The source already has an ingest that is queued or running. */
public class IngestAlreadyActiveException extends ApiException {

	public IngestAlreadyActiveException(String sourceId) {
		super(HttpStatus.CONFLICT, "INGEST_ALREADY_ACTIVE", "Ingest already active",
				"An ingest of '" + sourceId + "' is already queued or running. Wait until it has finished.");
	}

}
