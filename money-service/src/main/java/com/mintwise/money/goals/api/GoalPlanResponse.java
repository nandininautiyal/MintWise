package com.mintwise.money.goals.api;

import java.util.List;
import java.util.UUID;

import com.mintwise.money.goals.domain.GoalHorizon;
import com.mintwise.money.goals.domain.GoalPlanView;

/**
 * {@code GET /api/v1/goals/{id}/plan}. Every number comes from GoalPlanCalculator, never an LLM.
 *
 * @param monthlyPaise amount to put aside at the end of each month (whole rupees); 0 if on track
 * @param horizon how far away the goal is, with the product categories commonly used for it
 * @param assumptions every assumption behind the numbers, to show to the user
 * @param note the education-not-advice disclaimer
 */
public record GoalPlanResponse(UUID goalId, int months, long monthlyPaise, long targetPaise,
		long inflationAdjustedTargetPaise, long savedPaise, boolean onTrack, Horizon horizon,
		List<String> assumptions, String note) {

	static final String NOTE = "For education, not advice: these are product categories, not recommendations "
			+ "of any fund or scheme. Returns are assumptions, not promises. For personal advice, consult a "
			+ "SEBI-registered investment adviser.";

	public record Horizon(GoalHorizon code, String label, List<String> productCategories) {
	}

	static GoalPlanResponse from(GoalPlanView view) {
		GoalHorizon horizon = view.horizon();
		return new GoalPlanResponse(view.goalId(), view.plan().months(), view.plan().monthlyPaise(), view.targetPaise(),
				view.plan().inflationAdjustedTargetPaise(), view.savedPaise(), view.plan().onTrack(),
				new Horizon(horizon, horizon.label(), horizon.productCategories()), view.plan().assumptions(), NOTE);
	}

}
