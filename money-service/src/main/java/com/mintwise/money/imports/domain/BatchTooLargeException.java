package com.mintwise.money.imports.domain;

import com.mintwise.common.error.ApiException;
import org.springframework.http.HttpStatus;

/** 413: more rows in one import than we accept. The caller should split the batch. */
public class BatchTooLargeException extends ApiException {

	public BatchTooLargeException(int received, int max) {
		super(HttpStatus.CONTENT_TOO_LARGE, "BATCH_TOO_LARGE", "Batch too large",
				"A batch may hold at most " + max + " transactions; this one has " + received + ".");
	}

}
