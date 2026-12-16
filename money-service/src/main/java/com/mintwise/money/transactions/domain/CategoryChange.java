package com.mintwise.money.transactions.domain;

/**
 * What PATCH /transactions/{id} asks for.
 * @param categoryCode the new category, e.g. {@code DINING_OUT}
 * @param expectedVersion the version the client last read; a different stored version means 409
 * @param rememberForMerchant also save "this merchant is always this category" for future imports
 */
public record CategoryChange(String categoryCode, int expectedVersion, boolean rememberForMerchant) {
}
