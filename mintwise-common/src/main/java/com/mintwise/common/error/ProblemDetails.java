package com.mintwise.common.error;

import java.net.URI;
import java.util.Locale;

import com.mintwise.common.correlation.CorrelationId;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Builds the RFC 9457 problem details that every MintWise error response uses. Shared by
 * {@link GlobalExceptionHandler} and the security handlers, so the format lives in one place.
 */
public final class ProblemDetails {

	private static final String TYPE_PREFIX = "https://mintwise.dev/errors/";

	private ProblemDetails() {
		// static helpers only
	}

	/** A new problem with our fields already added. */
	public static ProblemDetail create(HttpStatusCode status, String code, String title, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(title);
		addMintwiseFields(problem, code);
		return problem;
	}

	/** Adds type, code and correlationId: the parts RFC 9457 leaves to each API. */
	public static void addMintwiseFields(ProblemDetail problem, String code) {
		// VALIDATION_FAILED -> https://mintwise.dev/errors/validation-failed
		problem.setType(URI.create(TYPE_PREFIX + code.toLowerCase(Locale.ROOT).replace('_', '-')));
		problem.setProperty("code", code);
		String correlationId = CorrelationId.current();
		if (correlationId != null) {
			problem.setProperty("correlationId", correlationId);
		}
	}

}
