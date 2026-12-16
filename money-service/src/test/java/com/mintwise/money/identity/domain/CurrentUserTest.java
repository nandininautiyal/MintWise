package com.mintwise.money.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Plain unit test: no Spring context. We fill the SecurityContext by hand and mock UserService. */
class CurrentUserTest {

	private final UserService userService = mock(UserService.class);

	private final CurrentUser currentUser = new CurrentUser(userService);

	@AfterEach
	void clearSecurityContext() {
		// The context lives on the thread; don't leak it into the next test.
		SecurityContextHolder.clearContext();
	}

	@Test
	void returnsSubjectOfTheJwt() {
		authenticateAs("dev-user-1");

		assertThat(currentUser.subject()).isEqualTo("dev-user-1");
	}

	@Test
	void idLooksUpTheUserBySubject() {
		UUID userId = UUID.randomUUID();
		given(userService.findOrCreateIdBySubject("dev-user-1")).willReturn(userId);
		authenticateAs("dev-user-1");

		assertThat(currentUser.id()).isEqualTo(userId);
	}

	@Test
	void idFailsWithoutTouchingTheDatabaseWhenNobodyIsAuthenticated() {
		assertThatIllegalStateException().isThrownBy(currentUser::id);
		verifyNoInteractions(userService);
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

	private static void authenticateAs(String subject) {
		Jwt jwt = Jwt.withTokenValue("token-value")
			.header("alg", "HS256")
			.subject(subject)
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(60))
			.build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
	}

}
