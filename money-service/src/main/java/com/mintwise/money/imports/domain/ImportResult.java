package com.mintwise.money.imports.domain;

/**
 * What an import did. Stored with the idempotency key, so a retry gets exactly this back.
 * @param received rows in the request
 * @param inserted rows actually written
 * @param duplicates rows skipped because the user already had them ({@code received - inserted})
 */
public record ImportResult(int received, int inserted, int duplicates) {
}
