package com.mintwise.assistant.knowledge.domain;

/** Stops an ingest run. The message is stored in the run, so it says what went wrong in plain words. */
public class IngestException extends RuntimeException {

	public IngestException(String message) {
		super(message);
	}

}
