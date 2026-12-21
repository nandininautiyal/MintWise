package com.mintwise.money.goals.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.mintwise.common.error.ValidationFailedException;
import com.mintwise.money.config.ClockConfig;
import com.mintwise.money.goals.infra.GoalRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

class GoalServiceTest {

	/** 00:30 IST on 21 December 2026, which is still 20 December in UTC. */
	private static final Clock JUST_AFTER_MIDNIGHT_IN_INDIA =
			Clock.fixed(Instant.parse("2026-12-20T19:00:00Z"), ClockConfig.INDIA);

	private static final UUID USER = UUID.randomUUID();

	private static final GoalAssumptions ASSUMPTIONS =
			new GoalAssumptions(600, new GoalAssumptions.ReturnBps(400, 700, 1000), "test source");

	private final GoalRepository repository = mock(GoalRepository.class);

	private final GoalService service = new GoalService(repository, ASSUMPTIONS, JUST_AFTER_MIDNIGHT_IN_INDIA);

	@Test
	void targetDateOfTodayInIndiaIsRejected() {
		// 21 Dec is "today" in India, even though it is still 20 Dec in UTC.
		assertThatThrownBy(() -> service.create(USER, details(LocalDate.of(2026, 12, 21), null)))
			.isInstanceOf(ValidationFailedException.class)
			.hasMessageContaining("future");
		verifyNoInteractions(repository);
	}

	@Test
	void targetDateOfTomorrowInIndiaIsAccepted() {
		saveLikeHibernate();

		GoalView goal = service.create(USER, details(LocalDate.of(2026, 12, 22), null));

		assertThat(goal.status()).isEqualTo(GoalStatus.ACTIVE);
		assertThat(goal.createdAt()).isEqualTo(JUST_AFTER_MIDNIGHT_IN_INDIA.instant());
	}

	@Test
	void targetDateMoreThan50YearsAheadIsRejected() {
		assertThatThrownBy(() -> service.create(USER, details(LocalDate.of(2076, 12, 22), null)))
			.isInstanceOf(ValidationFailedException.class)
			.hasMessageContaining("50 years");
	}

	@ParameterizedTest(name = "target {0} -> default {1} bps")
	@CsvSource(textBlock = """
			# today is 2026-12-21: 11 months away -> under 1 year
			2027-11-21, 400
			# 12 months -> 1 to 5 years
			2027-12-21, 700
			# 59 months -> 1 to 5 years
			2031-11-21, 700
			# 60 months -> 5 years or more
			2031-12-21, 1000
			""")
	void defaultReturnDependsOnTheHorizon(LocalDate targetDate, int expectedBps) {
		saveLikeHibernate();

		GoalView goal = service.create(USER, details(targetDate, null));

		assertThat(goal.assumedAnnualReturnBps()).isEqualTo(expectedBps);
		assertThat(goal.returnSetByUser()).isFalse();
	}

	@Test
	void usersOwnReturnIsKeptAndMarked() {
		saveLikeHibernate();

		GoalView goal = service.create(USER, details(LocalDate.of(2030, 1, 1), 850));

		assertThat(goal.assumedAnnualReturnBps()).isEqualTo(850);
		assertThat(goal.returnSetByUser()).isTrue();
	}

	@ParameterizedTest(name = "{0} to {1} -> {2} months")
	@CsvSource(textBlock = """
			# only full months count
			2026-12-20, 2027-12-20, 12
			2026-12-20, 2027-12-19, 11
			2026-12-20, 2027-01-19, 1
			# less than a month away still counts as 1
			2026-12-20, 2026-12-30, 1
			# day of month matters: 31 Jan to 30 Mar is only 1 full month (30 is before 31)
			2027-01-31, 2027-03-30, 1
			""")
	void monthsUntil(LocalDate today, LocalDate target, int expected) {
		assertThat(GoalService.monthsUntil(today, target)).isEqualTo(expected);
	}

	/** Like a real persist: Hibernate sets the @Version field to 0 when it saves a new entity. */
	private void saveLikeHibernate() {
		when(repository.save(any(Goal.class))).thenAnswer(call -> {
			Goal goal = call.getArgument(0);
			ReflectionTestUtils.setField(goal, "version", 0);
			return goal;
		});
	}

	private static GoalDetails details(LocalDate targetDate, Integer returnBps) {
		return new GoalDetails("Trip", 1000000, targetDate, 0, returnBps);
	}

}
