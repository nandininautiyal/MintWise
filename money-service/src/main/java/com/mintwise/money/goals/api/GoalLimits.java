package com.mintwise.money.goals.api;

/** Input limits shared by the goal request records. */
final class GoalLimits {

	/** Rs 1,000 crore. Far above any personal goal, and keeps the plan arithmetic far from overflow. */
	static final long MAX_PAISE = 1_000_000_000_000L;

	/** 30.00% a year: the highest assumed return a user may enter. */
	static final long MAX_RETURN_BPS = 3_000;

	private GoalLimits() {
	}

}
