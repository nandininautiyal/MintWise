package com.mintwise.assistant.config;

import com.mintwise.common.error.ProblemDetails;
import com.mintwise.llm.ModelUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns {@link ModelUnavailableException} from mintwise-llm into 503 {@code MODEL_UNAVAILABLE}
 * problem details (docs/lld-assistant.md, Section 8), in the same format as every other error.
 * <p>
 * mintwise-llm doesn't depend on mintwise-common, so its exception can't be an {@code ApiException};
 * this advice is where the service maps it. Ordered before mintwise-common's
 * {@code GlobalExceptionHandler}, whose catch-all would otherwise turn it into a 500.
 * <p>
 * The exception's message says what to do ("Run: ollama pull ...", "Start it with: ollama serve"),
 * so it is passed on as the detail. It names models and the Ollama URL, never prompt text.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ModelUnavailableExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ModelUnavailableExceptionHandler.class);

	@ExceptionHandler(ModelUnavailableException.class)
	public ResponseEntity<ProblemDetail> handleModelUnavailable(ModelUnavailableException ex) {
		// No stack trace: this is an expected state of the machine (Ollama stopped), not a bug.
		log.warn("Language model unavailable: {}", ex.getMessage());
		ProblemDetail problem = ProblemDetails.create(HttpStatus.SERVICE_UNAVAILABLE, "MODEL_UNAVAILABLE",
				"Language model unavailable", ex.getMessage());
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
	}

}
