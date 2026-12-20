package com.mintwise.money.spending.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import com.mintwise.common.error.ValidationFailedException;
import com.mintwise.money.config.ClockConfig;
import com.mintwise.money.transactions.domain.CategoryTotals;
import com.mintwise.money.transactions.domain.TransactionService;
import org.junit.jupiter.api.Test;

class SpendingServiceTest {

	/** 00:30 IST on 1 December 2026, which is still 30 November in UTC. */
	private static final Clock JUST_AFTER_MIDNIGHT_IN_INDIA =
			Clock.fixed(Instant.parse("2026-11-30T19:00:00Z"), ClockConfig.INDIA);

	private static final UUID USER = UUID.randomUUID();

	private final TransactionService transactionService = mock(TransactionService.class);

	private final SpendingService service = new SpendingService(transactionService, JUST_AFTER_MIDNIGHT_IN_INDIA);

	@Test
	void currentMonthUsesIndiasCalendar() {
		YearMonth december = YearMonth.of(2026, 12);
		when(transactionService.categoryTotals(USER, december)).thenReturn(new CategoryTotals(List.of(), 0));

		assertThat(service.summary(USER, december).month()).isEqualTo(december);
	}

	@Test
	void nextMonthIsRejectedWithoutTouchingTheDatabase() {
		assertThatThrownBy(() -> service.summary(USER, YearMonth.of(2027, 1)))
			.isInstanceOf(ValidationFailedException.class)
			.hasMessageContaining("future");
		verifyNoInteractions(transactionService);
	}

}
