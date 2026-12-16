package com.mintwise.money.transactions.api;

import java.time.LocalDate;
import java.util.UUID;

import com.mintwise.money.transactions.domain.CategorySource;
import com.mintwise.money.transactions.domain.Direction;
import com.mintwise.money.transactions.domain.TransactionView;

/**
 * One transaction as clients see it. {@code version} must be sent back on PATCH (optimistic
 * locking). Amounts are paise; dates are ISO {@code YYYY-MM-DD} (Jackson's default for LocalDate).
 */
public record TransactionResponse(UUID id, LocalDate date, long amountPaise, Direction direction,
		String description, String merchant, String category, CategorySource categorySource, int version) {

	static TransactionResponse from(TransactionView view) {
		return new TransactionResponse(view.id(), view.date(), view.amountPaise(), view.direction(),
				view.description(), view.merchant(), view.categoryCode(), view.categorySource(), view.version());
	}

}
