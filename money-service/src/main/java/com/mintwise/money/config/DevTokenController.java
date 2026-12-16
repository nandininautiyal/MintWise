package com.mintwise.money.config;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /dev/token}: a stand-in for a real login, dev profile only. You say who you want to
 * be and get a signed JWT back. That is only safe because the bean does not exist outside dev
 * (a test checks this) and because tokens signed with the local secret are worthless anywhere else.
 */
@RestController
@Profile("dev")
public class DevTokenController {

	private static final Duration LIFETIME = Duration.ofHours(1);

	/** Scopes this endpoint will put in a token. Ordinary user tokens have none. */
	private static final String ALLOWED_SCOPES_REGEX = "internal";

	/**
	 * @param subject who the token is about; becomes the {@code sub} claim
	 * @param scopes optional; {@code ["internal"]} for a service-to-service token
	 */
	public record DevTokenRequest(
			// 64: the size of users.auth_subject, where the subject ends up.
			@NotBlank @Size(max = 64)
			@Pattern(regexp = "[A-Za-z0-9._@-]+", message = "may contain only letters, digits and . _ @ -")
			String subject,
			List<@Pattern(regexp = ALLOWED_SCOPES_REGEX, message = "unknown scope; allowed: internal") String> scopes) {
	}

	/** Same field names as a standard OAuth2 token response, in camelCase. */
	public record DevTokenResponse(String accessToken, String tokenType, long expiresIn) {
	}

	private final JwtEncoder jwtEncoder;

	DevTokenController(JwtEncoder jwtEncoder) {
		this.jwtEncoder = jwtEncoder;
	}

	@PostMapping("/dev/token")
	DevTokenResponse issueToken(@Valid @RequestBody DevTokenRequest request) {
		Instant now = Instant.now();
		JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
			.issuer(DevSecurityConfig.ISSUER)
			.subject(request.subject())
			.issuedAt(now)
			.expiresAt(now.plus(LIFETIME));
		if (request.scopes() != null && !request.scopes().isEmpty()) {
			// OAuth2 convention: scopes are one space-separated string.
			claims.claim("scope", String.join(" ", request.scopes()));
		}
		// The header must name HS256; the encoder would otherwise assume RS256 and find no key.
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
		return new DevTokenResponse(token, "Bearer", LIFETIME.toSeconds());
	}

}
