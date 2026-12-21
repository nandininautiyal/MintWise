package com.mintwise.assistant.dev;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Checks dev tokens, dev profile only. assistant-service issues no tokens of its own: get one from
 * money-service's {@code POST /dev/token}. Both services read the same secret from the root's .env
 * and expect the same issuer, so a money-service dev token works here too.
 * <p>
 * Copied from money-service's DevSecurityConfig (decoder part only). Follow-up: move it into
 * mintwise-common as a separate small refactor (docs/lld-assistant.md, Section 12).
 */
@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class DevSecurityConfig {

	/** Must match money-service's DevSecurityConfig.ISSUER, which signs the tokens. */
	public static final String ISSUER = "mintwise-dev";

	/** HS256 needs a key of at least 256 bits. */
	private static final int MIN_SECRET_BYTES = 32;

	private final SecretKey secretKey;

	DevSecurityConfig(@Value("${mintwise.security.dev-jwt-secret}") String secret) {
		this.secretKey = toKey(secret);
	}

	/** Checks the signature, the expiry time ({@code exp}), the issuer and that there is a subject. */
	@Bean
	JwtDecoder jwtDecoder() {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey).macAlgorithm(MacAlgorithm.HS256).build();
		OAuth2TokenValidator<Jwt> hasSubject =
				new JwtClaimValidator<String>(JwtClaimNames.SUB, sub -> sub != null && !sub.isBlank());
		decoder.setJwtValidator(
				new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(ISSUER), hasSubject));
		return decoder;
	}

	/** Fails startup with a clear message instead of running with a missing or weak secret. */
	private static SecretKey toKey(String secret) {
		if (secret == null || secret.isBlank() || secret.startsWith("change-me")) {
			throw new IllegalStateException("MINTWISE_DEV_JWT_SECRET is not set. Copy .env.example to .env "
					+ "in the repository root and put a random value in it (the file explains how).");
		}
		byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
		if (bytes.length < MIN_SECRET_BYTES) {
			throw new IllegalStateException(
					"MINTWISE_DEV_JWT_SECRET must be at least " + MIN_SECRET_BYTES + " bytes long for HS256.");
		}
		return new SecretKeySpec(bytes, "HmacSHA256");
	}

}
