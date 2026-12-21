package com.mintwise.money.goals.domain;

/**
 * Stored as text in {@code goals.status}. ACHIEVED exists in the schema but nothing sets it in
 * v1; ARCHIVED is what DELETE does.
 */
public enum GoalStatus {
	ACTIVE, ACHIEVED, ARCHIVED
}
