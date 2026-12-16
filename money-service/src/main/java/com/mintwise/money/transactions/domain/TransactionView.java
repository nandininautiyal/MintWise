package com.mintwise.money.transactions.domain;

import java.time.LocalDate;
import java.util.UUID;

/** A read-only snapshot of a transaction: what TransactionService returns instead of the entity. */
public record TransactionView(UUID id, LocalDate date, long amountPaise, Direction direction, String description,
		String merchant, String categoryCode, CategorySource categorySource, int version) {

	static TransactionView from(Transaction txn) {
		return new TransactionView(txn.getId(), txn.getTxnDate(), txn.getAmountPaise(), txn.getDirection(),
				txn.getDescription(), txn.getMerchant(), txn.getCategoryCode(), txn.getCategorySource(),
				txn.getVersion());
	}

}
