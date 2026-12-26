package com.mintwise.assistant.knowledge.infra;

import com.mintwise.common.error.ApiException;
import org.springframework.http.HttpStatus;

/** A source file is missing, is not the version in sources.yaml, or doesn't have the expected text. */
public class CorpusException extends ApiException {

	public CorpusException(String detail) {
		super(HttpStatus.CONFLICT, "CORPUS_NOT_READABLE", "The corpus can't be read", detail);
	}

}
