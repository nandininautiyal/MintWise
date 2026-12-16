package com.mintwise.money;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import javax.crypto.spec.SecretKeySpec;

import com.mintwise.money.config.DevSecurityConfig;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Task 2: requests without a valid token get 401, with a dev token 200; /internal/** needs the
 * internal scope; every 401/403 uses the same problem-details format as other errors.
 */
@Import({ TestcontainersConfiguration.class, SecurityIntegrationTest.AccessDeniedTestController.class })
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class SecurityIntegrationTest {

	/**
	 * Test-only endpoint that throws AccessDeniedException from inside a controller, as a
	 * method-security check would. Nested in a test class, so the app's component scan skips it;
	 * only the @Import above adds it, to this test's context only.
	 */
	@RestController
	static class AccessDeniedTestController {

		@GetMapping("/api/v1/test/access-denied")
		String accessDenied() {
			throw new AccessDeniedException("not allowed");
		}

	}

	@Autowired
	private MockMvc mockMvc;

	/** The app's own dev encoder: tokens it signs are valid unless we tamper with the claims. */
	@Autowired
	private JwtEncoder devJwtEncoder;

	// ---- 401: who are you? ----

	@Test
	void noTokenGives401ProblemDetails() throws Exception {
		expectUnauthenticated(mockMvc.perform(get("/api/v1/auth/whoami")));
	}

	@Test
	void garbageTokenGives401() throws Exception {
		expectUnauthenticated(mockMvc.perform(get("/api/v1/auth/whoami").header(HttpHeaders.AUTHORIZATION,
				"Bearer not-a-jwt")));
	}

	@Test
	void tokenSignedWithAnotherSecretGives401() throws Exception {
		byte[] otherSecret = "a-different-secret-that-an-attacker-made-up-42".getBytes(StandardCharsets.UTF_8);
		JwtEncoder attackerEncoder =
				new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(otherSecret, "HmacSHA256")));
		String forged = encode(attackerEncoder, Instant.now(), DevSecurityConfig.ISSUER);

		expectUnauthenticated(mockMvc.perform(get("/api/v1/auth/whoami").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + forged)));
	}

	@Test
	void expiredTokenGives401() throws Exception {
		// Spring allows 60 seconds of clock difference, so expire it well before that.
		String expired = encode(devJwtEncoder, Instant.now().minusSeconds(600), DevSecurityConfig.ISSUER);

		expectUnauthenticated(mockMvc.perform(get("/api/v1/auth/whoami").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + expired)));
	}

	@Test
	void tokenFromAnotherIssuerGives401() throws Exception {
		String wrongIssuer = encode(devJwtEncoder, Instant.now(), "someone-else");

		expectUnauthenticated(mockMvc.perform(get("/api/v1/auth/whoami").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + wrongIssuer)));
	}

	// ---- 200 with a dev token ----

	@Test
	void whoamiReturnsSubjectAndNoScopesForUserToken() throws Exception {
		String token = DevTokens.userToken(mockMvc, "dev-user-1");

		mockMvc.perform(get("/api/v1/auth/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.subject").value("dev-user-1"))
			.andExpect(jsonPath("$.scopes").isEmpty());
	}

	@Test
	void whoamiShowsInternalScope() throws Exception {
		String token = DevTokens.internalToken(mockMvc, "ingestion-service");

		mockMvc.perform(get("/api/v1/auth/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.subject").value("ingestion-service"))
			.andExpect(jsonPath("$.scopes[0]").value("internal"));
	}

	// ---- 403: you may not ----

	@Test
	void internalEndpointWithoutInternalScopeGives403ProblemDetails() throws Exception {
		String token = DevTokens.userToken(mockMvc, "dev-user-1");

		expectForbidden(mockMvc.perform(get("/internal/v1/anything").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + token)));
	}

	@Test
	void internalEndpointWithInternalScopePassesSecurity() throws Exception {
		String token = DevTokens.internalToken(mockMvc, "ingestion-service");

		// No internal endpoints exist yet, so 404 proves security let the request through.
		mockMvc.perform(get("/internal/v1/anything").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void accessDeniedThrownInControllerGives403NotCatchAll500() throws Exception {
		String token = DevTokens.userToken(mockMvc, "dev-user-1");

		expectForbidden(mockMvc.perform(get("/api/v1/test/access-denied").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + token)));
	}

	// ---- open endpoints and dev token validation ----

	@Test
	void healthNeedsNoToken() throws Exception {
		mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@Test
	void devTokenRejectsBlankSubject() throws Exception {
		mockMvc.perform(post("/dev/token").contentType(MediaType.APPLICATION_JSON).content("{\"subject\":\" \"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void devTokenRejectsUnknownScope() throws Exception {
		mockMvc
			.perform(post("/dev/token").contentType(MediaType.APPLICATION_JSON)
				.content("{\"subject\":\"dev-user-1\",\"scopes\":[\"admin\"]}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// ---- helpers ----

	private static void expectUnauthenticated(ResultActions result) throws Exception {
		result.andExpect(status().isUnauthorized())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
			.andExpect(header().exists("X-Correlation-Id"))
			.andExpect(jsonPath("$.type").value("https://mintwise.dev/errors/unauthenticated"))
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
			.andExpect(jsonPath("$.correlationId").isNotEmpty());
	}

	private static void expectForbidden(ResultActions result) throws Exception {
		result.andExpect(status().isForbidden())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().exists("X-Correlation-Id"))
			.andExpect(jsonPath("$.type").value("https://mintwise.dev/errors/forbidden"))
			.andExpect(jsonPath("$.status").value(403))
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.correlationId").isNotEmpty());
	}

	/** A token issued at {@code issuedAt}, valid for 5 minutes from then. */
	private static String encode(JwtEncoder encoder, Instant issuedAt, String issuer) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(issuer)
			.subject("dev-user-1")
			.issuedAt(issuedAt)
			.expiresAt(issuedAt.plusSeconds(300))
			.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

}
