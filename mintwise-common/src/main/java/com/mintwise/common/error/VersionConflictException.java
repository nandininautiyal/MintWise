package com.mintwise.common.error;

import org.springframework.http.HttpStatus;

/**
 * Optimistic-locking failure: the client edited an older version of the record than the one
 * stored now, because someone else saved in between. The client should reload and retry.
 */
public class VersionConflictException extends ApiException {

	public VersionConflictException(String detail) {
		super(HttpStatus.CONFLICT, "VERSION_CONFLICT", "Version conflict", detail);
	}

}
