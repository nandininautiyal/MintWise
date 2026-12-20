package com.mintwise.money.transactions.api;

import com.mintwise.money.identity.domain.CurrentUser;
import com.mintwise.money.transactions.domain.TransactionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /internal/v1/merchant-overrides}: the user's category corrections, for
 * ingestion-service's categoriser ("the user said Corner Cafe is DINING_OUT, so use that").
 * <p>
 * Internal: SecurityConfig lets only tokens with the "internal" scope reach {@code /internal/**}.
 * The user is the token's subject, as everywhere else. No pagination: a user has a handful of
 * rules, not thousands.
 */
@RestController
class MerchantOverrideController {

	private final CurrentUser currentUser;

	private final TransactionService transactionService;

	MerchantOverrideController(CurrentUser currentUser, TransactionService transactionService) {
		this.currentUser = currentUser;
		this.transactionService = transactionService;
	}

	@GetMapping("/internal/v1/merchant-overrides")
	MerchantOverridesResponse list() {
		return MerchantOverridesResponse.from(transactionService.merchantOverrides(currentUser.id()));
	}

}
