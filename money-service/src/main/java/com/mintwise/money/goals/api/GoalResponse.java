package com.mintwise.money.goals.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.mintwise.money.goals.domain.GoalStatus;
import com.mintwise.money.goals.domain.GoalView;

/**
 * A goal as returned by the goals endpoints. Amounts in paise.
 *
 * @param returnSetByUser false when assumedAnnualReturnBps is the default for the horizon
 * @param version send this back in the next PUT (optimistic locking)
 */
public record GoalResponse(UUID id, String name, long targetPaise, LocalDate targetDate, long savedPaise,
		int assumedAnnualReturnBps, boolean returnSetByUser, GoalStatus status, Instant createdAt,
		Instant updatedAt, int version) {

	static GoalResponse from(GoalView goal) {
		return new GoalResponse(goal.id(), goal.name(), goal.targetPaise(), goal.targetDate(), goal.savedPaise(),
				goal.assumedAnnualReturnBps(), goal.returnSetByUser(), goal.status(), goal.createdAt(),
				goal.updatedAt(), goal.version());
	}

}
