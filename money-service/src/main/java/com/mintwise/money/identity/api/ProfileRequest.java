package com.mintwise.money.identity.api;

import com.mintwise.money.identity.domain.IncomeBand;
import com.mintwise.money.identity.domain.RiskComfort;
import com.mintwise.money.identity.domain.ProfileUpdate;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/v1/me/profile}. PUT replaces the whole profile: a field left out (or
 * null) is cleared. Limits match the columns in V1, so bad input is a 400 here, never a database
 * error. An unknown incomeBand or riskComfort is rejected while reading the JSON (also 400).
 *
 * @param version the {@code version} from the last GET /me; 409 if the profile changed since
 */
public record ProfileRequest(
		@Size(max = 80) String displayName,
		@Min(1900) @Max(2100) Integer birthYear,
		@Size(max = 80) String city,
		IncomeBand incomeBand,
		RiskComfort riskComfort,
		@NotNull Integer version) {

	ProfileUpdate toUpdate() {
		return new ProfileUpdate(displayName, birthYear, city, incomeBand, riskComfort, version);
	}

}
