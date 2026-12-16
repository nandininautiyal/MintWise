package com.mintwise.money.identity.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A read-only snapshot of a user, which is what UserService returns instead of the entity.
 * A record can't be lazily loaded or accidentally saved, so it is safe outside a transaction.
 */
public record UserProfile(UUID id, String email, String displayName, Integer birthYear, String city,
		IncomeBand incomeBand, RiskComfort riskComfort, Instant createdAt, Instant updatedAt, int version) {

	static UserProfile from(User user) {
		return new UserProfile(user.getId(), user.getEmail(), user.getDisplayName(), user.getBirthYear(),
				user.getCity(), user.getIncomeBand(), user.getRiskComfort(), user.getCreatedAt(),
				user.getUpdatedAt(), user.getVersion());
	}

}
