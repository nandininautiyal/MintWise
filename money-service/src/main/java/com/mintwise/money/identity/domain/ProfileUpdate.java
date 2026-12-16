package com.mintwise.money.identity.domain;

/**
 * New profile values, plus the version the client last read. The domain's own type, so the
 * service doesn't depend on the web layer's request record.
 */
public record ProfileUpdate(String displayName, Integer birthYear, String city, IncomeBand incomeBand,
		RiskComfort riskComfort, int expectedVersion) {
}
