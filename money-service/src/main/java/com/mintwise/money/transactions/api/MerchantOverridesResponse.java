package com.mintwise.money.transactions.api;

import java.util.List;

import com.mintwise.money.transactions.domain.MerchantOverrideView;

/**
 * Body of {@code GET /internal/v1/merchant-overrides}. Wrapped in an object rather than a bare
 * array, so fields can be added later without breaking callers.
 */
public record MerchantOverridesResponse(List<Item> items) {

	/** One rule: transactions from {@code merchantKey} go into {@code category}. */
	public record Item(String merchantKey, String category) {
	}

	static MerchantOverridesResponse from(List<MerchantOverrideView> views) {
		return new MerchantOverridesResponse(
				views.stream().map(view -> new Item(view.merchantKey(), view.categoryCode())).toList());
	}

}
