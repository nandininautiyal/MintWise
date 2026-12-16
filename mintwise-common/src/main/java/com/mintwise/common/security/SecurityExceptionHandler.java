package com.mintwise.common.security;

import com.mintwise.common.error.GlobalExceptionHandler;
import com.mintwise.common.error.ProblemDetails;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns Spring Security's two exceptions into problem details: 401 {@code UNAUTHENTICATED} and
 * 403 {@code FORBIDDEN}. They reach this class in two ways:
 * <ol>
 * <li>From the security filter chain, before any controller runs. The filters don't use advices,
 * so {@link ProblemDetailsAuthenticationEntryPoint} and {@link ProblemDetailsAccessDeniedHandler}
 * forward the exception here by hand.</li>
 * <li>From inside a controller or service, for example a method-security check. Spring MVC sends
 * those to the advices on its own.</li>
 * </ol>
 * Ordered first, so that {@link GlobalExceptionHandler}'s catch-all {@code Exception} handler
 * never sees these and turns them into a 500.
 * <p>
 * The {@code detail} texts are fixed on purpose: Spring's messages can mention why a token was
 * rejected, which helps an attacker more than a client.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityExceptionHandler {

	@ExceptionHandler(AuthenticationException.class)
	public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
		ProblemDetail problem = ProblemDetails.create(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
				"Authentication required", "A valid bearer token is required.");
		// RFC 6750: a 401 for a bearer-token API names the scheme the client should use.
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
			.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
			.body(problem);
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
		ProblemDetail problem = ProblemDetails.create(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied",
				"Your token does not allow this request.");
		return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
	}

}
