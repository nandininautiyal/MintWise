package com.mintwise.money.transactions.domain;

import java.time.LocalDate;

/**
 * Optional filters for the transaction list. A null field means "don't filter on this".
 * {@code from} and {@code to} are both inclusive.
 */
public record TransactionFilter(LocalDate from, LocalDate to, String categoryCode) {
}
