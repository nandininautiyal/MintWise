package com.mintwise.money.imports.domain;

import com.mintwise.common.error.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 409: another request with the same idempotency key is running right now. The caller should
 * wait a little and retry; the retry then gets the stored response.
 */
public class IdempotencyInProgressException extends ApiException {

	public IdempotencyInProgressException() {
		super(HttpStatus.CONFLICT, "IDEMPOTENCY_IN_PROGRESS", "Request already in progress",
				"A request with this Idempotency-Key is being processed. Retry after a short wait.");
	}

}
