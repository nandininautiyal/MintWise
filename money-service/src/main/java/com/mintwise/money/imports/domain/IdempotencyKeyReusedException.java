package com.mintwise.money.imports.domain;

import com.mintwise.common.error.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 422: the idempotency key was already used for a different request body. Retrying will not
 * help; the caller has a bug (two different requests must never share a key).
 */
public class IdempotencyKeyReusedException extends ApiException {

	public IdempotencyKeyReusedException() {
		super(HttpStatus.UNPROCESSABLE_CONTENT, "IDEMPOTENCY_KEY_REUSED", "Idempotency key reused",
				"This Idempotency-Key was already used with a different request body.");
	}

}
