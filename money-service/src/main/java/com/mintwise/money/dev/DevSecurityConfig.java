package com.mintwise.money.dev;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Everything the dev profile needs to issue and check its own tokens. None of these beans exist
 * in any other profile, so the dev token endpoint and the local secret cannot be used outside dev.
 * <p>
 * Dev tokens use HS256: one shared secret (from .env) both signs and checks them. Cognito, later,
 * signs with a private key and we check with its public key; only the decoder changes.
 */
@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class DevSecurityConfig {

	/** The {@code iss} claim of every dev token. The decoder rejects tokens from anyone else. */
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

	/** Signs the tokens that {@link DevTokenController} hands out. */
	@Bean
	JwtEncoder jwtEncoder() {
		return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
	}

	/**
	 * A small filter chain for the URLs anyone may call in dev, without a token: {@code /dev/token}
	 * (the "login" of the dev profile) and the OpenAPI docs (the spec and Swagger UI's own pages;
	 * the API calls Swagger UI makes still need the token). Order 1, so it is tried before the main
	 * chain in SecurityConfig. In other profiles this chain doesn't exist, so these URLs need a token.
	 */
	@Bean
	@Order(1)
	SecurityFilterChain devTokenSecurityFilterChain(HttpSecurity http) {
		http.securityMatcher("/dev/token", "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
			.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.csrf(csrf -> csrf.disable());
		return http.build();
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
