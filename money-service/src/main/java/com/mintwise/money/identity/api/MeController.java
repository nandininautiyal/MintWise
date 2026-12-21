package com.mintwise.money.identity.api;

import com.mintwise.money.config.ApiErrors;
import com.mintwise.money.identity.domain.CurrentUser;
import com.mintwise.money.identity.domain.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's own account. There is no user id in any URL or body: the user always comes from
 * the token, through {@link CurrentUser}, so nobody can ask for someone else's profile.
 */
@RestController
@Tag(name = "Me")
@RequestMapping("/api/v1/me")
class MeController {

	private final CurrentUser currentUser;

	private final UserService userService;

	MeController(CurrentUser currentUser, UserService userService) {
		this.currentUser = currentUser;
		this.userService = userService;
	}

	/** The current user; the first call creates them. */
	@Operation(summary = "Get the current user (created on first call)")
	@GetMapping
	ProfileResponse me() {
		return ProfileResponse.from(userService.getProfile(currentUser.id()));
	}

	@Operation(summary = "Replace the profile (send the version you read)")
	@ApiErrors({ 400, 409 })
	@PutMapping("/profile")
	ProfileResponse updateProfile(@Valid @RequestBody ProfileRequest request) {
		return ProfileResponse.from(userService.updateProfile(currentUser.id(), request.toUpdate()));
	}

}
