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
 * Body of {@code POST /api/v1/goals}. Amounts in paise. "targetDate must be in the future" is
 * checked by GoalService, which knows India's "today" from the Clock bean.
 *
 * @param savedPaise already saved; 0 if left out
 * @param assumedAnnualReturnBps your own assumed return a year (1200 = 12.00%); if left out, the
 * default for the goal's horizon is used
 */
public record CreateGoalRequest(
		@NotBlank @Size(max = 80) String name,
		@NotNull @Positive @Max(GoalLimits.MAX_PAISE) Long targetPaise,
		@NotNull LocalDate targetDate,
		@PositiveOrZero @Max(GoalLimits.MAX_PAISE) Long savedPaise,
		@Min(0) @Max(GoalLimits.MAX_RETURN_BPS) Integer assumedAnnualReturnBps) {

	GoalDetails toDetails() {
		return new GoalDetails(name, targetPaise, targetDate, (savedPaise == null) ? 0 : savedPaise,
				assumedAnnualReturnBps);
	}

}
