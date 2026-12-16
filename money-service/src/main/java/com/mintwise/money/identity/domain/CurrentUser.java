package com.mintwise.money.identity.domain;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Who is making the current request. Controllers and services ask this instead of reading the
 * token themselves, so they don't care whether the token came from /dev/token or Cognito.
 * <p>
 * For now it only gives the token's subject ({@code sub} claim). Task 3 adds {@code id()},
 * which maps the subject to our own {@code users} row.
 * <p>
 * Spring Security puts the checked token in the {@link SecurityContextHolder}, which is tied to
 * the current request's thread. This is a bean (not a static helper) so it can be injected and
 * replaced in tests, and so it can use UserService later.
 */
@Component
public class CurrentUser {

	/**
	 * The {@code sub} claim of the caller's token.
	 * @throws IllegalStateException if called outside an authenticated request: a programming
	 * error, because the security rules let no unauthenticated request reach our code.
	 */
	public String subject() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
			return jwtAuthentication.getToken().getSubject();
		}
		throw new IllegalStateException("No JWT-authenticated caller on this thread");
	}

}
