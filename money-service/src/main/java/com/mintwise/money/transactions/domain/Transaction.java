package com.mintwise.money.transactions.domain;

import java.time.Instant;
import java.time.LocalDate;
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
 * One row of {@code transactions}. Like {@code User}, it never leaves the service layer:
 * {@link TransactionService} hands out {@link TransactionView} records instead.
 * <p>
 * The category is stored as its code (a String) rather than a link to a {@link Category} object,
 * which keeps loading simple; the service checks the code exists before setting it.
 */
@Entity
@Table(name = "transactions")
public class Transaction {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(name = "txn_date", nullable = false, updatable = false)
	private LocalDate txnDate;

	@Column(name = "amount_paise", nullable = false, updatable = false)
	private long amountPaise;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private Direction direction;

	@Column(nullable = false, updatable = false)
	private String description;

	@Column(updatable = false)
	private String merchant;

	@Column(name = "category_code", nullable = false)
	private String categoryCode;

	@Enumerated(EnumType.STRING)
	@Column(name = "category_source", nullable = false)
	private CategorySource categorySource;

	@Column(name = "statement_id", updatable = false)
	private UUID statementId;

	/** CHAR(64) in the database (a SHA-256 in hex); the annotation tells Hibernate so. */
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "dedup_hash", nullable = false, updatable = false, length = 64)
	private String dedupHash;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	/** Optimistic locking, as in {@code User}: every UPDATE checks and increments it. */
	@Version
	private Integer version;

	/** For JPA only. */
	protected Transaction() {
	}

	/** A new transaction, not yet saved. {@code version} stays null so Spring Data knows it is new. */
	Transaction(UUID id, UUID userId, NewTransaction data, String dedupHash, Instant now) {
		this.id = id;
		this.userId = userId;
		this.txnDate = data.date();
		this.amountPaise = data.amountPaise();
		this.direction = data.direction();
		this.description = data.description();
		this.merchant = data.merchant();
		this.categoryCode = data.categoryCode();
		this.categorySource = data.categorySource();
		this.statementId = null;
		this.dedupHash = dedupHash;
		this.createdAt = now;
		this.updatedAt = now;
	}

	/** The user chose a category. USER always wins over any automatic source. */
	void recategorise(String newCategoryCode) {
		this.categoryCode = newCategoryCode;
		this.categorySource = CategorySource.USER;
	}

	@PreUpdate
	void touchUpdatedAt() {
		this.updatedAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public LocalDate getTxnDate() {
		return txnDate;
	}

	public long getAmountPaise() {
		return amountPaise;
	}

	public Direction getDirection() {
		return direction;
	}

	public String getDescription() {
		return description;
	}

	public String getMerchant() {
		return merchant;
	}

	public String getCategoryCode() {
		return categoryCode;
	}

	public CategorySource getCategorySource() {
		return categorySource;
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
