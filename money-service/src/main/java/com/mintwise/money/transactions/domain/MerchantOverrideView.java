package com.mintwise.money.transactions.domain;

/**
 * One of the user's category corrections: "transactions from this merchant are this category".
 * @param merchantKey trimmed, lower-case merchant name (see {@code TransactionService.merchantKey})
 */
public record MerchantOverrideView(String merchantKey, String categoryCode) {
}
