package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.mintwise.money.dev.DevSecurityConfig;
import com.mintwise.money.dev.DevSeedController;
import com.mintwise.money.dev.DevTokenController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Proves that outside the dev profile the dev endpoints (token, seed) do not exist at all.
 * <p>
 * Without "dev" the app has no JwtDecoder (in production one comes from Cognito), so this test
 * supplies a mock decoder that accepts the token "valid-token".
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DevTokenAbsentTest {

	@Autowired
	private ApplicationContext context;

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@Test
	void devBeansAreNotCreated() {
		assertThat(context.getBeansOfType(DevTokenController.class)).isEmpty();
		assertThat(context.getBeansOfType(DevSecurityConfig.class)).isEmpty();
		assertThat(context.getBeansOfType(DevSeedController.class)).isEmpty();
	}

	@Test
	void devTokenUrlWithoutTokenIsJustAnotherProtectedUrl() throws Exception {
		// Not opened up as in dev: the main chain asks for a token like for any other URL.
		mockMvc.perform(post("/dev/token").contentType(MediaType.APPLICATION_JSON).content("{\"subject\":\"x\"}"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void devTokenUrlDoesNotExistEvenForAnAuthenticatedCaller() throws Exception {
		givenAValidToken();

		mockMvc
			.perform(post("/dev/token").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"subject\":\"x\"}"))
			.andExpect(status().isNotFound());
	}

	@Test
	void seedUrlDoesNotExistEvenForAnAuthenticatedCaller() throws Exception {
		givenAValidToken();

		mockMvc.perform(post("/dev/seed-transactions").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
			.andExpect(status().isNotFound());
	}

	@Test
	void openApiDocsNeedATokenLikeAnyOtherUrl() throws Exception {
		mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
	}

	@Test
	void openApiDocsDoNotExistEvenForAnAuthenticatedCaller() throws Exception {
		givenAValidToken();

		mockMvc.perform(get("/v3/api-docs").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
			.andExpect(status().isNotFound());
		mockMvc.perform(get("/swagger-ui/index.html").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
			.andExpect(status().isNotFound());
	}

	/** The mock decoder accepts "valid-token" as a token for the subject "someone". */
	private void givenAValidToken() {
		Jwt jwt = Jwt.withTokenValue("valid-token")
			.header("alg", "HS256")
			.subject("someone")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(60))
			.build();
		given(jwtDecoder.decode(anyString())).willReturn(jwt);
	}

}
