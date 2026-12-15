package com.mintwise.common.correlation;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request a correlation ID.
 * <p>
 * On the way in: reuse the caller's {@code X-Correlation-Id} if it looks safe, otherwise create
 * a new UUID; put it in the response header and in the logging MDC. On the way out: clear the
 * MDC, because the server reuses threads and the next request must not inherit this ID.
 * <p>
 * Runs first of all filters (highest precedence), so that responses produced by later filters,
 * such as security's 401, also carry the ID.
 */
public class CorrelationIdFilter extends OncePerRequestFilter implements Ordered {

	/**
	 * What we accept from callers: letters, digits and dashes, 1 to 64 characters. A UUID fits.
	 * Anything else (newlines, very long values) is replaced, so a caller cannot write fake
	 * lines into our logs ("log injection").
	 */
	private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String correlationId = resolve(request.getHeader(CorrelationId.HEADER));

		// Set the header before the rest of the chain runs: once the body starts streaming,
		// headers can no longer be added.
		response.setHeader(CorrelationId.HEADER, correlationId);
		MDC.put(CorrelationId.MDC_KEY, correlationId);
		try {
			filterChain.doFilter(request, response);
		}
		finally {
			MDC.remove(CorrelationId.MDC_KEY);
		}
	}

	private static String resolve(String incoming) {
		if (incoming != null && SAFE_ID.matcher(incoming).matches()) {
			return incoming;
		}
		return UUID.randomUUID().toString();
	}

	@Override
	public int getOrder() {
		return Ordered.HIGHEST_PRECEDENCE;
	}

}
