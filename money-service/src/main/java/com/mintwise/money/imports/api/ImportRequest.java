package com.mintwise.money.imports.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.mintwise.money.imports.domain.ImportBatch;
import com.mintwise.money.transactions.domain.CategorySource;
import com.mintwise.money.transactions.domain.Direction;
import com.mintwise.money.transactions.domain.NewTransaction;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /internal/v1/transaction-imports}: one batch of a statement.
 * <p>
 * No {@code @Size(max = 500)} on the list: too many rows must be 413 BATCH_TOO_LARGE, not the 400
 * that Bean Validation gives, so the service checks the size. {@code List<@Valid Row>} validates
 * every row; sizes match the database columns.
 */
public record ImportRequest(
		@NotNull UUID statementId,
		@NotNull @Positive Integer batchNo,
		@NotEmpty List<@NotNull @Valid Row> transactions) {

	/** One transaction, already cleaned and categorised by ingestion-service. */
	public record Row(
			@NotNull LocalDate date,
			@NotNull @Positive Long amountPaise,
			@NotNull Direction direction,
			@NotBlank @Size(max = 255) String description,
			@Size(max = 120) String merchant,
			@NotBlank @Size(max = 30) String category,
			@NotNull CategorySource categorySource) {

		NewTransaction toNewTransaction() {
			return new NewTransaction(date, amountPaise, direction, description, merchant, category, categorySource);
		}

	}

	ImportBatch toBatch() {
		return new ImportBatch(statementId, batchNo, transactions.stream().map(Row::toNewTransaction).toList());
	}

}
