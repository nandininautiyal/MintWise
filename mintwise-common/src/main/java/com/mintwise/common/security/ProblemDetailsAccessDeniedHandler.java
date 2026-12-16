package com.mintwise.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Called by the security filter chain when an authenticated caller lacks a permission (403),
 * for example a token without the {@code internal} scope on {@code /internal/**}. Forwards to
 * {@link SecurityExceptionHandler} for the same reason as
 * {@link ProblemDetailsAuthenticationEntryPoint}.
 */
public class ProblemDetailsAccessDeniedHandler implements AccessDeniedHandler {

	private final HandlerExceptionResolver resolver;

	public ProblemDetailsAccessDeniedHandler(HandlerExceptionResolver resolver) {
		this.resolver = resolver;
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response,
			AccessDeniedException accessDeniedException) {
		resolver.resolveException(request, response, null, accessDeniedException);
	}

}
