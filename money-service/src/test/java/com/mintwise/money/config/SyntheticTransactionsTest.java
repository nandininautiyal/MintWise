package com.mintwise.money.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Random;

import com.mintwise.money.transactions.domain.Direction;
import com.mintwise.money.transactions.domain.NewTransaction;
import org.junit.jupiter.api.Test;

class SyntheticTransactionsTest {

	private static final LocalDate FROM = LocalDate.of(2026, 9, 17);

	private static final LocalDate TO = LocalDate.of(2026, 12, 16);

	private final List<NewTransaction> data = SyntheticTransactions.generate(FROM, TO, new Random(42));

	@Test
	void coversThreeMonthsWithSalaryEachMonth() {
		assertThat(data).allSatisfy(t -> assertThat(t.date()).isBetween(FROM, TO));
		assertThat(data).filteredOn(t -> t.categoryCode().equals("SALARY"))
			.hasSize(3)
			.allSatisfy(t -> assertThat(t.direction()).isEqualTo(Direction.CREDIT));
		assertThat(data).extracting(NewTransaction::categoryCode)
			.contains("RENT", "FOOD_DELIVERY", "TRANSPORT", "GROCERIES", "SUBSCRIPTIONS", "INVESTMENTS");
	}

	@Test
	void amountsArePositivePaiseAndTextFitsTheColumns() {
		assertThat(data).allSatisfy(t -> {
			assertThat(t.amountPaise()).isPositive();
			assertThat(t.description()).hasSizeLessThanOrEqualTo(255);
		});
	}

	@Test
	void sameSeedGivesTheSameData() {
		assertThat(SyntheticTransactions.generate(FROM, TO, new Random(42))).isEqualTo(data);
	}

}
