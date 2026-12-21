package com.mintwise.money.goals.domain;

import java.time.LocalDate;

/**
 * The fields a user sets on a goal, for create and update.
 *
 * @param assumedAnnualReturnBps the user's own assumed return, or null to use the default for
 * the goal's horizon from config
 */
public record GoalDetails(String name, long targetPaise, LocalDate targetDate, long savedPaise,
		Integer assumedAnnualReturnBps) {
}
