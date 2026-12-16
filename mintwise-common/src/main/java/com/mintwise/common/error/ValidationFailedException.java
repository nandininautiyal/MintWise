package com.mintwise.common.error;

import org.springframework.http.HttpStatus;

/**
 * The request is well-formed but breaks a rule that Bean Validation annotations can't express,
 * for example an unknown category code, a date range that ends before it starts, or a
 * pagination cursor that can't be decoded. Same 400 VALIDATION_FAILED as annotation failures,
 * so clients handle both the same way.
 */
public class ValidationFailedException extends ApiException {

	public ValidationFailedException(String detail) {
		super(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed", detail);
	}

}
