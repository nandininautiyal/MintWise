package com.mintwise.money.imports.domain;

/**
 * A row of {@code idempotency_keys}, as far as the service needs it.
 * @param requestHash SHA-256 of the request that first used the key
 * @param body the response body we sent, as JSON
 */
public record StoredResponse(String requestHash, int status, String body) {
}
