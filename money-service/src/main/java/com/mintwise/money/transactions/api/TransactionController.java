package com.mintwise.money.transactions.api;

import java.time.LocalDate;
import java.util.UUID;

import com.mintwise.money.config.ApiErrors;
import com.mintwise.money.identity.domain.CurrentUser;
import com.mintwise.money.transactions.domain.TransactionFilter;
import com.mintwise.money.transactions.domain.TransactionPage;
import com.mintwise.money.transactions.domain.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's transactions. As everywhere, the user comes from the token via {@link CurrentUser},
 * never from the URL or body.
 */
@RestController
@Tag(name = "Transactions")
@RequestMapping("/api/v1/transactions")
class TransactionController {

	static final int DEFAULT_LIMIT = 50;

	static final int MAX_LIMIT = 200;

	private final CurrentUser currentUser;

	private final TransactionService transactionService;

	TransactionController(CurrentUser currentUser, TransactionService transactionService) {
		this.currentUser = currentUser;
		this.transactionService = transactionService;
	}

	/**
	 * {@code GET /api/v1/transactions?from&to&category&limit&cursor}, newest first.
	 * <p>
	 * {@code @Min}/{@code @Max} on a request parameter: Spring MVC validates method parameters
	 * that carry constraint annotations ("method validation") and answers 400 when they fail.
	 * A date that isn't {@code YYYY-MM-DD} also gives 400, because conversion fails.
	 */
	@Operation(summary = "List transactions, newest first (keyset pagination)")
	@ApiErrors({ 400 })
	@GetMapping
	PageResponse<TransactionResponse> list(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) String category,
			@RequestParam(defaultValue = "" + DEFAULT_LIMIT) @Min(1) @Max(MAX_LIMIT) int limit,
			@RequestParam(required = false) String cursor) {
		TransactionPage page =
				transactionService.list(currentUser.id(), new TransactionFilter(from, to, category), cursor, limit);
		return new PageResponse<>(page.items().stream().map(TransactionResponse::from).toList(), page.nextCursor());
	}

	/** {@code PATCH /api/v1/transactions/{id}}: change the category. */
	@Operation(summary = "Change a transaction's category (send the version you read)")
	@ApiErrors({ 400, 404, 409 })
	@PatchMapping("/{id}")
	TransactionResponse changeCategory(@PathVariable UUID id, @Valid @RequestBody CategoryUpdateRequest request) {
		return TransactionResponse.from(transactionService.recategorise(currentUser.id(), id, request.toChange()));
	}

}
