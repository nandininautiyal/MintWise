package com.mintwise.money.goals.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A read-only snapshot of a goal, which is what {@link GoalService} returns instead of the entity. */
public record GoalView(UUID id, String name, long targetPaise, LocalDate targetDate, long savedPaise,
		int assumedAnnualReturnBps, boolean returnSetByUser, GoalStatus status, Instant createdAt,
		Instant updatedAt, int version) {

	static GoalView from(Goal goal) {
		return new GoalView(goal.getId(), goal.getName(), goal.getTargetPaise(), goal.getTargetDate(),
				goal.getSavedPaise(), goal.getAssumedAnnualReturnBps(), goal.isReturnSetByUser(), goal.getStatus(),
				goal.getCreatedAt(), goal.getUpdatedAt(), goal.getVersion());
	}

}
