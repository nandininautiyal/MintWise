package com.mintwise.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Called by the security filter chain when a request has no valid token (401).
 * <p>
 * The filters run before Spring MVC, so {@code @RestControllerAdvice} classes never see their
 * exceptions. Instead of writing JSON by hand here, we pass the exception to Spring MVC's
 * {@link HandlerExceptionResolver}: the same machinery that sends controller exceptions to the
 * advices. {@link SecurityExceptionHandler} then builds the response, so 401s look exactly like
 * every other error, correlation ID included.
 */
public class ProblemDetailsAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final HandlerExceptionResolver resolver;

	public ProblemDetailsAuthenticationEntryPoint(HandlerExceptionResolver resolver) {
		this.resolver = resolver;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) {
		// handler is null: no controller was chosen yet.
		resolver.resolveException(request, response, null, authException);
	}

}
