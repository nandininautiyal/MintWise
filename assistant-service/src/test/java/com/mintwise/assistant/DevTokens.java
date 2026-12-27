package com.mintwise.assistant;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import javax.crypto.spec.SecretKeySpec;

import com.mintwise.assistant.dev.DevSecurityConfig;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Builds the same token money-service's DevTokenController issues: HS256 with the shared dev secret,
 * issuer "mintwise-dev". assistant-service has no encoder of its own, so tests make one here.
 */
final class DevTokens {

	private DevTokens() {
		// static helper only
	}

	/** A valid token for {@code subject}, signed with {@code devSecret}, good for 5 minutes. */
	static String sign(String devSecret, String subject) {
		return sign(devSecret, subject, null);
	}

	/** Same, with a scope such as "internal"; null for none. */
	static String sign(String devSecret, String subject, String scope) {
		byte[] secret = devSecret.getBytes(StandardCharsets.UTF_8);
		NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(secret, "HmacSHA256")));
		Instant now = Instant.now();
		JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
			.issuer(DevSecurityConfig.ISSUER)
			.subject(subject)
			.issuedAt(now)
			.expiresAt(now.plusSeconds(300));
		if (scope != null) {
			claims.claim("scope", scope);
		}
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
	}

}
