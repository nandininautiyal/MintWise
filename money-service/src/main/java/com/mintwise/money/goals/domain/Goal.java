package com.mintwise.money.goals.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * One row of {@code goals}. Never leaves the goals feature: {@link GoalService} hands out
 * {@link GoalView} records. Changes are written back by Hibernate's dirty checking at the end of
 * the service's transaction.
 */
@Entity
@Table(name = "goals")
public class Goal {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(nullable = false)
	private String name;

	@Column(name = "target_paise", nullable = false)
	private long targetPaise;

	@Column(name = "target_date", nullable = false)
	private LocalDate targetDate;

	@Column(name = "saved_paise", nullable = false)
	private long savedPaise;

	@Column(name = "assumed_annual_return_bps", nullable = false)
	private int assumedAnnualReturnBps;

	@Column(name = "return_set_by_user", nullable = false)
	private boolean returnSetByUser;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private GoalStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	/** Optimistic locking, as on {@code User}: null means "not saved yet" to Spring Data. */
	@Version
	private Integer version;

	/** For JPA only. */
	protected Goal() {
	}

	Goal(UUID id, UUID userId, GoalDetails details, int assumedAnnualReturnBps, boolean returnSetByUser,
			Instant now) {
		this.id = id;
		this.userId = userId;
		this.status = GoalStatus.ACTIVE;
		this.createdAt = now;
		apply(details, assumedAnnualReturnBps, returnSetByUser, now);
	}

	/** Replaces every user-set field: PUT semantics. */
	void update(GoalDetails details, int assumedAnnualReturnBps, boolean returnSetByUser, Instant now) {
		apply(details, assumedAnnualReturnBps, returnSetByUser, now);
	}

	void archive(Instant now) {
		this.status = GoalStatus.ARCHIVED;
		this.updatedAt = now;
	}

	boolean isArchived() {
		return status == GoalStatus.ARCHIVED;
	}

	private void apply(GoalDetails details, int assumedAnnualReturnBps, boolean returnSetByUser, Instant now) {
		this.name = details.name();
		this.targetPaise = details.targetPaise();
		this.targetDate = details.targetDate();
		this.savedPaise = details.savedPaise();
		this.assumedAnnualReturnBps = assumedAnnualReturnBps;
		this.returnSetByUser = returnSetByUser;
		this.updatedAt = now;
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getName() {
		return name;
	}

	public long getTargetPaise() {
		return targetPaise;
	}

	public LocalDate getTargetDate() {
		return targetDate;
	}

	public long getSavedPaise() {
		return savedPaise;
	}

	public int getAssumedAnnualReturnBps() {
		return assumedAnnualReturnBps;
	}

	public boolean isReturnSetByUser() {
		return returnSetByUser;
	}

	public GoalStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public Integer getVersion() {
		return version;
	}

}
