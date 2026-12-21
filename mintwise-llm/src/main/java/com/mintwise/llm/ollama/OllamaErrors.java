package com.mintwise.llm.ollama;

import java.net.http.HttpTimeoutException;
import java.time.Duration;

import com.mintwise.llm.ModelUnavailableException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Turns the HTTP errors of a call to Ollama into {@link ModelUnavailableException} with a message
 * that says what to do. Blocking calls (RestClient) and streaming calls (WebClient) fail with
 * different exception classes for the same problem, so both are handled here.
 * <p>
 * What Ollama sends when a model isn't pulled was checked by hand against Ollama 0.40.25 (the API
 * docs don't describe it): {@code 404 {"error":"model 'x' not found"}} from both /api/chat and
 * /api/embed.
 */
final class OllamaErrors {

	private OllamaErrors() {
		// static helper only
	}

	/**
	 * @param error what the call threw
	 * @param model the model the call was for, named in the message
	 * @return a {@link ModelUnavailableException}, or {@code error} itself if it isn't an
	 *         availability problem (for example a 400 caused by a bug in our request)
	 */
	static RuntimeException translate(RuntimeException error, String model, String baseUrl, Duration readTimeout) {
		Integer status = httpStatus(error);
		if (status != null) {
			if (status == 404) {
				return new ModelUnavailableException(
						"The model '" + model + "' is not installed in Ollama. Run: ollama pull " + model, error);
			}
			if (status >= 500) {
				return new ModelUnavailableException("Ollama failed to run the model '" + model + "' (HTTP " + status
						+ "). Check the Ollama log, for example for too little free memory.", error);
			}
			return error;
		}
		if (error instanceof ResourceAccessException || error instanceof WebClientRequestException) {
			if (hasCause(error, HttpTimeoutException.class)) {
				return new ModelUnavailableException(
						"Ollama did not answer within " + readable(readTimeout) + " (model '" + model + "').", error);
			}
			return new ModelUnavailableException(
					"Ollama is not reachable at " + baseUrl + ". Is it running? Start it with: ollama serve", error);
		}
		return error;
	}

	/** The HTTP status Ollama answered with, or null if no answer came back. */
	private static Integer httpStatus(RuntimeException error) {
		if (error instanceof RestClientResponseException response) {
			return response.getStatusCode().value();
		}
		if (error instanceof WebClientResponseException response) {
			return response.getStatusCode().value();
		}
		return null;
	}

	/** "120 seconds", or "300 ms" below one second. */
	private static String readable(Duration duration) {
		return (duration.toMillis() < 1000) ? duration.toMillis() + " ms" : duration.toSeconds() + " seconds";
	}

	private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
		for (Throwable t = error; t != null; t = t.getCause()) {
			if (type.isInstance(t)) {
				return true;
			}
		}
		return false;
	}

}
