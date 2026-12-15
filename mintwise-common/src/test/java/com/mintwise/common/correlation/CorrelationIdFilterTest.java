package com.mintwise.common.correlation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.FilterChain;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Plain unit test: no Spring context, just the filter with mock request and response objects. */
class CorrelationIdFilterTest {

	private final CorrelationIdFilter filter = new CorrelationIdFilter();

	private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/anything");

	private final MockHttpServletResponse response = new MockHttpServletResponse();

	/** Remembers the MDC value seen while the rest of the chain was running. */
	private final AtomicReference<String> idSeenInChain = new AtomicReference<>();

	private final FilterChain recordingChain = (req, res) -> idSeenInChain.set(MDC.get(CorrelationId.MDC_KEY));

	@Test
	void createsNewUuidWhenRequestHasNoHeader() throws Exception {
		filter.doFilter(request, response, recordingChain);

		String id = response.getHeader(CorrelationId.HEADER);
		assertThat(id).isNotBlank();
		assertThat(UUID.fromString(id)).isNotNull(); // throws if not a UUID
		assertThat(idSeenInChain.get()).isEqualTo(id);
	}

	@Test
	void reusesSafeIdSentByCaller() throws Exception {
		request.addHeader(CorrelationId.HEADER, "abc-123");

		filter.doFilter(request, response, recordingChain);

		assertThat(response.getHeader(CorrelationId.HEADER)).isEqualTo("abc-123");
		assertThat(idSeenInChain.get()).isEqualTo("abc-123");
	}

	@Test
	void replacesIdThatCouldInjectFakeLogLines() throws Exception {
		request.addHeader(CorrelationId.HEADER, "abc\nERROR fake log line");

		filter.doFilter(request, response, recordingChain);

		assertThat(response.getHeader(CorrelationId.HEADER)).doesNotContain("fake");
		assertThat(UUID.fromString(response.getHeader(CorrelationId.HEADER))).isNotNull();
	}

	@Test
	void replacesIdLongerThan64Characters() throws Exception {
		request.addHeader(CorrelationId.HEADER, "a".repeat(65));

		filter.doFilter(request, response, recordingChain);

		assertThat(response.getHeader(CorrelationId.HEADER)).hasSize(36); // a fresh UUID
	}

	@Test
	void clearsMdcAfterRequest() throws Exception {
		filter.doFilter(request, response, recordingChain);

		assertThat(idSeenInChain.get()).isNotNull();
		assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();
	}

	@Test
	void clearsMdcEvenWhenChainThrows() {
		FilterChain failingChain = (req, res) -> {
			throw new IllegalStateException("boom");
		};

		assertThatThrownBy(() -> filter.doFilter(request, response, failingChain))
			.isInstanceOf(IllegalStateException.class);
		assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();
	}

}
