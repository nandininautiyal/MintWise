package com.mintwise.common.correlation;

import org.slf4j.MDC;

/**
 * Names and helpers for the correlation ID: one ID per request, sent back in a response header,
 * written into every log line (through the MDC) and passed on to other services.
 */
public final class CorrelationId {

	/** HTTP header that carries the ID, in requests from other services and in every response. */
	public static final String HEADER = "X-Correlation-Id";

	/** Key in the logging MDC. The log pattern reads it with %X{correlationId}. */
	public static final String MDC_KEY = "correlationId";

	private CorrelationId() {
		// constants and static helpers only
	}

	/**
	 * The correlation ID of the request being handled on this thread, or {@code null} when
	 * called outside a request (for example in a scheduled job).
	 */
	public static String current() {
		return MDC.get(MDC_KEY);
	}

}
