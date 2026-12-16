package com.mintwise.money.transactions.api;

import com.mintwise.money.transactions.domain.CategoryChange;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of PATCH /api/v1/transactions/{id}. Whether the category exists is checked by the service
 * against the categories table, not here, so the list of codes lives in one place.
 * @param version the version you last read; required, so you can't overwrite a change you never saw
 * @param rememberForMerchant optional, default false: also use this category for the merchant's
 * future transactions
 */
public record CategoryUpdateRequest(
		// 30: the size of categories.code.
		@NotBlank @Size(max = 30) String category,
		@NotNull Integer version,
		Boolean rememberForMerchant) {

	CategoryChange toChange() {
		return new CategoryChange(category, version, Boolean.TRUE.equals(rememberForMerchant));
	}

}
