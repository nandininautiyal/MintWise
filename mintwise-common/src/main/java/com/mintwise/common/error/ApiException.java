package com.mintwise.common.error;

import org.springframework.http.HttpStatus;

/**
 * Base class for exceptions that services throw on purpose and that map to a known error
 * response. {@link GlobalExceptionHandler} turns them into problem details.
 * <p>
 * Each service defines its own subclasses for its own domain (for example
 * {@code IdempotencyKeyReusedException} in money-service). Only generic, domain-free subclasses
 * belong in this library.
 */
public abstract class ApiException extends RuntimeException {

	private final HttpStatus status;

	private final String code;

	private final String title;

	/**
	 * @param status HTTP status of the response
	 * @param code stable, upper-case code that clients switch on, for example {@code NOT_FOUND}
	 * @param title short summary that is the same for every occurrence of this error
	 * @param detail explanation of this occurrence; shown to the client, so no personal data
	 */
	protected ApiException(HttpStatus status, String code, String title, String detail) {
		super(detail);
		this.status = status;
		this.code = code;
		this.title = title;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}

	public String getTitle() {
		return title;
	}

}
