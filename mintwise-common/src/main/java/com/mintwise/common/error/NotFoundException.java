package com.mintwise.common.error;

import org.springframework.http.HttpStatus;

/**
 * The resource does not exist, or it belongs to another user. Both cases give the same 404,
 * so a caller cannot probe which IDs exist.
 */
public class NotFoundException extends ApiException {

	public NotFoundException(String detail) {
		super(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found", detail);
	}

}
