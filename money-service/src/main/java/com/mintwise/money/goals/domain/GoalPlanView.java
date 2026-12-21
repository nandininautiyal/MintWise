package com.mintwise.money.goals.domain;

import java.util.UUID;

/** A goal's plan: the calculator's numbers plus the goal amounts and the horizon. */
public record GoalPlanView(UUID goalId, long targetPaise, long savedPaise, GoalHorizon horizon, GoalPlan plan) {
}
