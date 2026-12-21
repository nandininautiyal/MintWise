package com.mintwise.money.spending.api;

import java.time.YearMonth;

import com.mintwise.money.config.ApiErrors;
import com.mintwise.money.identity.domain.CurrentUser;
import com.mintwise.money.spending.domain.SpendingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The caller's monthly spending summary. The user comes from the token, never the URL. */
@RestController
@Tag(name = "Spending")
@RequestMapping("/api/v1/spending")
class SpendingController {

	private final CurrentUser currentUser;

	private final SpendingService spendingService;

	SpendingController(CurrentUser currentUser, SpendingService spendingService) {
		this.currentUser = currentUser;
		this.spendingService = spendingService;
	}

	/**
	 * {@code GET /api/v1/spending/summary?month=2026-11}.
	 * <p>
	 * Spring converts the text to a {@link YearMonth} before our code runs (strict
	 * {@code YYYY-MM}). A missing parameter or one that doesn't convert ("2026-13", "2026-1")
	 * gives 400 through the shared error handler.
	 */
	@Operation(summary = "Monthly spending summary by category")
	@ApiErrors({ 400 })
	@GetMapping("/summary")
	MonthlySummaryResponse summary(@RequestParam YearMonth month) {
		return MonthlySummaryResponse.from(spendingService.summary(currentUser.id(), month));
	}

}
