package com.mintwise.money.identity.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One row of {@code users}. A JPA entity: Hibernate loads rows into these objects and, inside a
 * transaction, writes back any field we change ("dirty checking"), so there is no save() call
 * for updates.
 * <p>
 * Never leaves the service layer: {@link UserService} hands out {@link UserProfile} records.
 * New rows are inserted with plain SQL ({@code UserRepository.insertIfAbsent}), not through this
 * class, to handle two first requests at once; see UserService.
 */
@Entity
@Table(name = "users")
public class User {

	@Id
	private UUID id;

	@Column(name = "auth_subject", nullable = false, updatable = false)
	private String authSubject;

	private String email;

	@Column(name = "display_name")
	private String displayName;

	/** SMALLINT in the database; the annotation tells Hibernate so (ddl-auto=validate checks it). */
	@Column(name = "birth_year")
	@JdbcTypeCode(SqlTypes.SMALLINT)
	private Integer birthYear;

	private String city;

	/** Stored as the enum's name ('L5_10'), never its position, so reordering the enum is safe. */
	@Enumerated(EnumType.STRING)
	@Column(name = "income_band")
	private IncomeBand incomeBand;

	@Enumerated(EnumType.STRING)
	@Column(name = "risk_comfort")
	private RiskComfort riskComfort;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	/**
	 * Optimistic locking: every UPDATE Hibernate writes ends in {@code WHERE version = ?} and
	 * increments this. If another transaction changed the row first, 0 rows match and Hibernate
	 * throws instead of silently overwriting. A wrapper type (Integer, not int) because Spring
	 * Data treats {@code version == null} as "new entity".
	 */
	@Version
	private Integer version;

	/** JPA needs a no-argument constructor to build objects from rows. Not for our code. */
	protected User() {
	}

	/** Replaces all profile fields: PUT semantics, a field left out becomes empty. */
	void updateProfile(String displayName, Integer birthYear, String city, IncomeBand incomeBand,
			RiskComfort riskComfort) {
		this.displayName = displayName;
		this.birthYear = birthYear;
		this.city = city;
		this.incomeBand = incomeBand;
		this.riskComfort = riskComfort;
	}

	/** JPA lifecycle callback: Hibernate calls this just before it writes an UPDATE. */
	@PreUpdate
	void touchUpdatedAt() {
		this.updatedAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public String getAuthSubject() {
		return authSubject;
	}

	public String getEmail() {
		return email;
	}

	public String getDisplayName() {
		return displayName;
	}

	public Integer getBirthYear() {
		return birthYear;
	}

	public String getCity() {
		return city;
	}

	public IncomeBand getIncomeBand() {
		return incomeBand;
	}

	public RiskComfort getRiskComfort() {
		return riskComfort;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}

	public Integer getVersion() {
		return version;
	}

}
