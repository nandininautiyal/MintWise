package com.mintwise.money.spending.domain;

import java.time.Clock;
import java.time.YearMonth;
import java.util.UUID;

import com.mintwise.common.error.ValidationFailedException;
import com.mintwise.money.transactions.domain.TransactionService;
import org.springframework.stereotype.Service;

/**
 * Monthly spending summaries. Reads the totals through {@link TransactionService} (the
 * transactions feature's public entry point, never its repositories) and leaves the arithmetic to
 * {@link SpendingSummaryCalculator}.
 */
@Service
public class SpendingService {

	private final TransactionService transactionService;

	private final Clock clock;

	public SpendingService(TransactionService transactionService, Clock clock) {
		this.transactionService = transactionService;
		this.clock = clock;
	}

	/**
	 * The summary of {@code month} for the user. The current month is allowed (it is simply not
	 * finished yet); a later month gives 400.
	 */
	public SpendingSummary summary(UUID userId, YearMonth month) {
		if (month.isAfter(YearMonth.now(clock))) {
			throw new ValidationFailedException("month must not be in the future");
		}
		return SpendingSummaryCalculator.calculate(month, transactionService.categoryTotals(userId, month));
	}

}
