package com.mintwise.common.error;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import com.mintwise.common.correlation.CorrelationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every exception that leaves a controller into an RFC 9457 problem-details response:
 * <pre>
 * {
 *   "type": "https://mintwise.dev/errors/validation-failed",
 *   "title": "Request validation failed",
 *   "status": 400,
 *   "detail": "...",
 *   "code": "VALIDATION_FAILED",
 *   "correlationId": "c0a8012e-..."
 * }
 * </pre>
 * Spring's own exceptions (unknown URL, wrong method, unreadable JSON, Bean Validation) are
 * handled by the parent class {@link ResponseEntityExceptionHandler}; we only add our fields in
 * {@link #handleExceptionInternal}. Our own exceptions and unexpected ones have handlers below.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final String TYPE_PREFIX = "https://mintwise.dev/errors/";

	private static final String INTERNAL_ERROR_DETAIL =
			"Something went wrong on our side. Quote the correlation ID if you contact support.";

	/** One bad field of a request body, listed in the {@code errors} property. */
	public record FieldViolation(String field, String message) {
	}

	/** Exceptions our services throw on purpose. */
	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ProblemDetail> handleApiException(ApiException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
		problem.setTitle(ex.getTitle());
		addMintwiseFields(problem, ex.getCode());
		return ResponseEntity.status(ex.getStatus()).body(problem);
	}

	/**
	 * Anything nobody expected. The client gets only a generic message and the correlation ID;
	 * the stack trace goes to the log, where the same correlation ID finds it.
	 */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
		log.error("Unhandled exception", ex);
		ProblemDetail problem =
				ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR_DETAIL);
		addMintwiseFields(problem, "INTERNAL_ERROR");
		return ResponseEntity.internalServerError().body(problem);
	}

	/**
	 * Every exception handled by the parent class ends up here, with a ProblemDetail body that
	 * Spring has already filled in. We add our fields to it.
	 */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
		if (response != null && response.getBody() instanceof ProblemDetail problem) {
			String code = codeFor(statusCode);
			if (statusCode.is5xxServerError()) {
				log.error("Request failed inside Spring MVC", ex);
				problem.setDetail(INTERNAL_ERROR_DETAIL);
			}
			if (code.equals("VALIDATION_FAILED")) {
				problem.setTitle("Request validation failed");
			}
			if (ex instanceof MethodArgumentNotValidException invalid) {
				problem.setProperty("errors", fieldViolations(invalid));
			}
			addMintwiseFields(problem, code);
		}
		return response;
	}

	/** Our stable code for errors that Spring raises, chosen by HTTP status. */
	private static String codeFor(HttpStatusCode statusCode) {
		return switch (statusCode.value()) {
			case 400 -> "VALIDATION_FAILED";
			case 401 -> "UNAUTHENTICATED";
			case 404 -> "NOT_FOUND";
			case 500 -> "INTERNAL_ERROR";
			default -> {
				// For example 405 -> METHOD_NOT_ALLOWED, 415 -> UNSUPPORTED_MEDIA_TYPE.
				HttpStatus known = HttpStatus.resolve(statusCode.value());
				yield (known != null) ? known.name() : "HTTP_" + statusCode.value();
			}
		};
	}

	private static List<FieldViolation> fieldViolations(MethodArgumentNotValidException ex) {
		return ex.getBindingResult()
			.getFieldErrors()
			.stream()
			.map(error -> new FieldViolation(error.getField(), error.getDefaultMessage()))
			.toList();
	}

	/** Adds type, code and correlationId: the parts RFC 9457 leaves to each API. */
	private static void addMintwiseFields(ProblemDetail problem, String code) {
		// VALIDATION_FAILED -> https://mintwise.dev/errors/validation-failed
		problem.setType(URI.create(TYPE_PREFIX + code.toLowerCase(Locale.ROOT).replace('_', '-')));
		problem.setProperty("code", code);
		String correlationId = CorrelationId.current();
		if (correlationId != null) {
			problem.setProperty("correlationId", correlationId);
		}
	}

}
