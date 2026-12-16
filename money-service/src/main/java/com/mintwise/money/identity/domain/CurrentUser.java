package com.mintwise.money.identity.domain;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Who is making the current request. Controllers and services ask this instead of reading the
 * token themselves, so they don't care whether the token came from /dev/token or Cognito.
 * <p>
 * Spring Security puts the checked token in the {@link SecurityContextHolder}, which is tied to
 * the current request's thread. This is a bean (not a static helper) so it can be injected and
 * replaced in tests.
 */
@Component
public class CurrentUser {

	private final UserService userService;

	public CurrentUser(UserService userService) {
		this.userService = userService;
	}

	/**
	 * Our own id ({@code users.id}) for the caller. Creates the users row on the caller's first
	 * request. Use this, never an id from the request body, to scope every query on user data.
	 */
	public UUID id() {
		return userService.findOrCreateIdBySubject(subject());
	}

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
