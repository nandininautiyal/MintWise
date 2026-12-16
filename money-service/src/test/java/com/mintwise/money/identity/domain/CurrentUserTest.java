package com.mintwise.money.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Plain unit test: no Spring context, we fill the SecurityContext by hand. */
class CurrentUserTest {

	private final CurrentUser currentUser = new CurrentUser();

	@AfterEach
	void clearSecurityContext() {
		// The context lives on the thread; don't leak it into the next test.
		SecurityContextHolder.clearContext();
	}

	@Test
	void returnsSubjectOfTheJwt() {
		Jwt jwt = Jwt.withTokenValue("token-value")
			.header("alg", "HS256")
			.subject("dev-user-1")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(60))
			.build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

		assertThat(currentUser.subject()).isEqualTo("dev-user-1");
	}

	@Test
	void failsWhenNobodyIsAuthenticated() {
		assertThatIllegalStateException().isThrownBy(currentUser::subject);
	}

	@Test
	void failsForANonJwtAuthentication() {
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("someone", "pw"));

		assertThatIllegalStateException().isThrownBy(currentUser::subject);
	}

}
