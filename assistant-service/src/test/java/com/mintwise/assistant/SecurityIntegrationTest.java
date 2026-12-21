package com.mintwise.assistant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import javax.crypto.spec.SecretKeySpec;

import com.mintwise.assistant.dev.DevSecurityConfig;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Task A0: /api/** needs a token, and a token signed the way money-service's /dev/token signs it
 * (same secret, same issuer) is accepted here.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class SecurityIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	/** The shared dev secret, from application-test.properties in tests. */
	@Value("${mintwise.security.dev-jwt-secret}")
	private String devSecret;

	@Test
	void apiWithoutTokenGives401ProblemDetails() throws Exception {
		mockMvc.perform(get("/api/v1/anything"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
			.andExpect(header().exists("X-Correlation-Id"))
			.andExpect(jsonPath("$.type").value("https://mintwise.dev/errors/unauthenticated"))
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
			.andExpect(jsonPath("$.correlationId").isNotEmpty());
	}

	@Test
	void tokenSignedLikeMoneyServiceDevTokenPassesSecurity() throws Exception {
		String token = signWithSharedSecret("dev-user-1");

		// No /api endpoints exist yet, so 404 (not 401) proves security accepted the token.
		mockMvc.perform(get("/api/v1/anything").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void healthNeedsNoToken() throws Exception {
		mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	/**
	 * Builds the same token money-service's DevTokenController issues: HS256 with the shared
	 * secret, issuer "mintwise-dev". assistant-service has no encoder of its own, so we make one here.
	 */
	private String signWithSharedSecret(String subject) {
		byte[] secret = devSecret.getBytes(StandardCharsets.UTF_8);
		NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(secret, "HmacSHA256")));
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(DevSecurityConfig.ISSUER)
			.subject(subject)
			.issuedAt(now)
			.expiresAt(now.plusSeconds(300))
			.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

}
