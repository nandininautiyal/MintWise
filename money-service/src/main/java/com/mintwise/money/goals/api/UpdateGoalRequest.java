package com.mintwise.money.goals.api;

import java.time.LocalDate;

import com.mintwise.money.goals.domain.GoalDetails;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/v1/goals/{id}}. PUT replaces the whole goal: savedPaise left out
 * becomes 0, and assumedAnnualReturnBps left out goes back to the default for the (new) horizon.
 *
 * @param version the {@code version} from the last read; 409 if the goal changed since
 */
public record UpdateGoalRequest(
		@NotBlank @Size(max = 80) String name,
		@NotNull @Positive @Max(GoalLimits.MAX_PAISE) Long targetPaise,
		@NotNull LocalDate targetDate,
		@PositiveOrZero @Max(GoalLimits.MAX_PAISE) Long savedPaise,
		@Min(0) @Max(GoalLimits.MAX_RETURN_BPS) Integer assumedAnnualReturnBps,
		@NotNull Integer version) {

	GoalDetails toDetails() {
		return new GoalDetails(name, targetPaise, targetDate, (savedPaise == null) ? 0 : savedPaise,
				assumedAnnualReturnBps);
	}

}
