package com.mintwise.money.imports.api;

import com.mintwise.common.error.ValidationFailedException;
import com.mintwise.money.identity.domain.CurrentUser;
import com.mintwise.money.imports.domain.ImportResult;
import com.mintwise.money.imports.domain.TransactionImportService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /internal/v1/transaction-imports}: ingestion-service sends one batch of a statement.
 * <p>
 * Internal: SecurityConfig lets only tokens with the "internal" scope reach {@code /internal/**}.
 * The user is the token's subject (LLD Section 7 notes how this works in production).
 */
@RestController
class TransactionImportController {

	static final String IDEMPOTENCY_KEY = "Idempotency-Key";

	/** The size of idempotency_keys.idem_key. */
	static final int MAX_KEY_LENGTH = 100;

	private final CurrentUser currentUser;

	private final TransactionImportService importService;

	TransactionImportController(CurrentUser currentUser, TransactionImportService importService) {
		this.currentUser = currentUser;
		this.importService = importService;
	}

	/**
	 * A missing header is a 400 from Spring ({@code @RequestHeader} is required by default).
	 * <p>
	 * The header's length is checked here by hand rather than with {@code @NotBlank @Size} on the
	 * parameter: a constraint on a plain parameter switches Spring to "method validation", which
	 * reports body errors differently and would drop the per-field {@code errors} list from our
	 * 400 responses.
	 */
	@PostMapping("/internal/v1/transaction-imports")
	ImportResult importBatch(@RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
			@Valid @RequestBody ImportRequest request) {
		if (idempotencyKey.isBlank() || idempotencyKey.length() > MAX_KEY_LENGTH) {
			throw new ValidationFailedException(
					IDEMPOTENCY_KEY + " must be 1 to " + MAX_KEY_LENGTH + " characters long");
		}
		return importService.importBatch(currentUser.id(), idempotencyKey, request.toBatch());
	}

}
