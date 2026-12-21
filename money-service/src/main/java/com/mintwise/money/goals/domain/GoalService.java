package com.mintwise.money.goals.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mintwise.common.error.NotFoundException;
import com.mintwise.common.error.ValidationFailedException;
import com.mintwise.common.error.VersionConflictException;
import com.mintwise.money.goals.infra.GoalRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Goals and their plans: the public entry point of the goals feature. Every method takes the
 * caller's user id, and a goal of another user is "not found" (404, never 403).
 * <p>
 * Archived goals (DELETE) behave as gone: hidden from the list and 404 on read, update and plan.
 * "Today" is India's date, from the {@link Clock} bean.
 */
@Service
public class GoalService {

	/** Plans further out than this make little sense, and it keeps the arithmetic far from overflow. */
	static final int MAX_YEARS_AHEAD = 50;

	private static final String CONFLICT_DETAIL = "The goal was changed by another request. Reload it and try again.";

	private final GoalRepository goals;

	private final GoalAssumptions assumptions;

	private final Clock clock;

	private final GoalPlanCalculator calculator = new GoalPlanCalculator();

	public GoalService(GoalRepository goals, GoalAssumptions assumptions, Clock clock) {
		this.goals = goals;
		this.assumptions = assumptions;
		this.clock = clock;
	}

	@Transactional
	public GoalView create(UUID userId, GoalDetails details) {
		LocalDate today = LocalDate.now(clock);
		checkTargetDate(details.targetDate(), today);
		Goal goal = new Goal(UUID.randomUUID(), userId, details, returnBps(details, today),
				details.assumedAnnualReturnBps() != null, Instant.now(clock));
		return GoalView.from(goals.save(goal));
	}

	@Transactional(readOnly = true)
	public List<GoalView> list(UUID userId) {
		return goals.findByUserIdAndStatusNotOrderByTargetDateAscCreatedAtAsc(userId, GoalStatus.ARCHIVED)
			.stream()
			.map(GoalView::from)
			.toList();
	}

	@Transactional(readOnly = true)
	public GoalView get(UUID userId, UUID goalId) {
		return GoalView.from(loadVisible(userId, goalId));
	}

	/**
	 * Replaces the goal's fields if the client edited the version stored now; otherwise 409.
	 * Same two checks as {@code UserService.updateProfile}: compare versions up front (two
	 * browser tabs), and let Hibernate's {@code WHERE version = ?} catch a save that lands
	 * between our read and our write.
	 */
	@Transactional
	public GoalView update(UUID userId, UUID goalId, GoalDetails details, int expectedVersion) {
		Goal goal = loadVisible(userId, goalId);
		if (goal.getVersion() != expectedVersion) {
			throw new VersionConflictException(CONFLICT_DETAIL);
		}
		LocalDate today = LocalDate.now(clock);
		checkTargetDate(details.targetDate(), today);
		goal.update(details, returnBps(details, today), details.assumedAnnualReturnBps() != null,
				Instant.now(clock));
		try {
			goals.flush();
		}
		catch (OptimisticLockingFailureException ex) {
			throw new VersionConflictException(CONFLICT_DETAIL);
		}
		return GoalView.from(goal);
	}

	/** Archives the goal. Archiving an archived goal again does nothing (DELETE is idempotent). */
	@Transactional
	public void archive(UUID userId, UUID goalId) {
		Goal goal = goals.findByIdAndUserId(goalId, userId).orElseThrow(GoalService::notFound);
		if (!goal.isArchived()) {
			goal.archive(Instant.now(clock));
		}
	}

	/**
	 * The monthly amount needed and the assumptions behind it. The return is the one stored on
	 * the goal; inflation is the current config value.
	 */
	@Transactional(readOnly = true)
	public GoalPlanView plan(UUID userId, UUID goalId) {
		Goal goal = loadVisible(userId, goalId);
		LocalDate today = LocalDate.now(clock);
		if (!goal.getTargetDate().isAfter(today)) {
			throw new ValidationFailedException(
					"The goal's target date has passed. Update the target date to get a plan.");
		}
		int months = monthsUntil(today, goal.getTargetDate());
		GoalHorizon horizon = GoalHorizon.forMonths(months);
		GoalPlan calculated = calculator.plan(new GoalPlanInput(goal.getTargetPaise(), goal.getSavedPaise(), months,
				goal.getAssumedAnnualReturnBps(), assumptions.inflationBps()));

		List<String> allAssumptions = new ArrayList<>(calculated.assumptions());
		if (goal.isReturnSetByUser()) {
			allAssumptions.add("Return set by you");
		}
		else {
			allAssumptions.add("Default return for goals " + horizon.label().toLowerCase()
					+ " away. Source: " + assumptions.source());
		}
		if (months > GoalPlanCalculator.INFLATION_THRESHOLD_MONTHS) {
			allAssumptions.add("Inflation rate source: " + assumptions.source());
		}
		GoalPlan plan = new GoalPlan(calculated.monthlyPaise(), calculated.inflationAdjustedTargetPaise(), months,
				allAssumptions);
		return new GoalPlanView(goal.getId(), goal.getTargetPaise(), goal.getSavedPaise(), horizon, plan);
	}

	/**
	 * Whole calendar months from today to the target date, at least 1. Counting only full months
	 * gives a slightly higher monthly amount: the safe direction. 20 Dec 2026 to 19 Dec 2027 is
	 * 11 months; a target 10 days away counts as 1 month (save it all now).
	 */
	static int monthsUntil(LocalDate today, LocalDate targetDate) {
		return (int) Math.max(1, ChronoUnit.MONTHS.between(today, targetDate));
	}

	/** The user's own return if they gave one, otherwise the config default for the horizon. */
	private int returnBps(GoalDetails details, LocalDate today) {
		if (details.assumedAnnualReturnBps() != null) {
			return details.assumedAnnualReturnBps();
		}
		GoalHorizon horizon = GoalHorizon.forMonths(monthsUntil(today, details.targetDate()));
		return assumptions.defaultReturnBps(horizon);
	}

	/** Strictly after today on India's calendar, and at most 50 years ahead. */
	private static void checkTargetDate(LocalDate targetDate, LocalDate today) {
		if (!targetDate.isAfter(today)) {
			throw new ValidationFailedException("targetDate must be in the future");
		}
		if (targetDate.isAfter(today.plusYears(MAX_YEARS_AHEAD))) {
			throw new ValidationFailedException("targetDate must be at most " + MAX_YEARS_AHEAD + " years ahead");
		}
	}

	private Goal loadVisible(UUID userId, UUID goalId) {
		Goal goal = goals.findByIdAndUserId(goalId, userId).orElseThrow(GoalService::notFound);
		if (goal.isArchived()) {
			throw notFound();
		}
		return goal;
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Goal not found");
	}

}
