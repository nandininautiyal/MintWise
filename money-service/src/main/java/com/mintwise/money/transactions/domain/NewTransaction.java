package com.mintwise.money.transactions.domain;

import java.time.LocalDate;

/** The data for a transaction to be created. The service adds id, user, hash and timestamps. */
public record NewTransaction(LocalDate date, long amountPaise, Direction direction, String description,
		String merchant, String categoryCode, CategorySource categorySource) {
}
