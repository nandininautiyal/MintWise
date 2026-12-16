package com.mintwise.money.identity.api;

import java.util.List;

import com.mintwise.money.identity.domain.CurrentUser;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/v1/auth/whoami}: shows what the server sees in your token. For manual testing. */
@RestController
class WhoAmIController {

	private static final String SCOPE_PREFIX = "SCOPE_";

	private final CurrentUser currentUser;

	WhoAmIController(CurrentUser currentUser) {
		this.currentUser = currentUser;
	}

	/**
	 * Spring MVC fills in {@code authentication} from the security context, like it fills in a
	 * request body. Its authorities hold the scopes as {@code SCOPE_xxx}, next to other entries
	 * Spring Security may add, so we keep only the scope ones.
	 */
	@GetMapping("/api/v1/auth/whoami")
	WhoAmIResponse whoami(JwtAuthenticationToken authentication) {
		List<String> scopes = authentication.getAuthorities()
			.stream()
			.map(GrantedAuthority::getAuthority)
			.filter(authority -> authority.startsWith(SCOPE_PREFIX))
			.map(authority -> authority.substring(SCOPE_PREFIX.length()))
			.sorted()
			.toList();
		return new WhoAmIResponse(currentUser.subject(), scopes);
	}

}
