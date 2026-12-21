package com.mintwise.llm;

/**
 * The model can't answer right now: the model server isn't running or reachable, the model isn't
 * installed, the server failed to run it, or it took longer than the read timeout.
 * <p>
 * A plain exception on purpose: this library knows nothing about HTTP responses. Each service
 * decides what a caller sees; assistant-service turns it into 503 {@code MODEL_UNAVAILABLE}
 * problem details.
 * <p>
 * The message says what to do about it (for example which model to pull). It never contains
 * prompt text.
 */
public class ModelUnavailableException extends RuntimeException {

	public ModelUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}

}
