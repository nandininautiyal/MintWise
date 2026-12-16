package com.mintwise.money.transactions.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

/**
 * One row of the {@code categories} reference table (seeded by V1). Only read, never written:
 * {@code @Immutable} tells Hibernate to skip dirty checking and refuse updates.
 * <p>
 * We check codes against this table before writing, so an unknown code gives a clean 400 rather
 * than a foreign-key error from the database.
 */
@Entity
@Table(name = "categories")
@Immutable
public class Category {

	@Id
	private String code;

	private String label;

	private String kind;

	protected Category() {
	}

	public String getCode() {
		return code;
	}

	public String getLabel() {
		return label;
	}

	public String getKind() {
		return kind;
	}

}
