package com.mintwise.money.identity.api;

import java.time.Instant;
import java.util.UUID;

import com.mintwise.money.identity.domain.IncomeBand;
import com.mintwise.money.identity.domain.RiskComfort;
import com.mintwise.money.identity.domain.UserProfile;

/**
 * The current user, as returned by {@code GET /api/v1/me} and {@code PUT /api/v1/me/profile}.
 * Leaves out the token subject and deletion fields; consent fields come with the consents endpoint.
 *
 * @param version send this back in the next PUT (optimistic locking)
 */
public record ProfileResponse(UUID id, String email, String displayName, Integer birthYear, String city,
		IncomeBand incomeBand, RiskComfort riskComfort, Instant createdAt, Instant updatedAt, int version) {

	static ProfileResponse from(UserProfile profile) {
		return new ProfileResponse(profile.id(), profile.email(), profile.displayName(), profile.birthYear(),
				profile.city(), profile.incomeBand(), profile.riskComfort(), profile.createdAt(),
				profile.updatedAt(), profile.version());
	}

}
