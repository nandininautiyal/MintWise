package com.mintwise.money.identity.domain;

import java.time.Instant;
import java.util.UUID;

import com.mintwise.common.error.NotFoundException;
import com.mintwise.common.error.VersionConflictException;
import com.mintwise.money.identity.infra.UserRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Users and their profiles. The public entry point of the identity feature: other features use
 * this (or {@link CurrentUser}), never {@link UserRepository} or the {@link User} entity.
 * <p>
 * {@code @Transactional}: Spring starts a database transaction before each such method and
 * commits after it, or rolls back if a RuntimeException escapes.
 */
@Service
public class UserService {

	private static final String CONFLICT_DETAIL =
			"The profile was changed by another request. Reload it and try again.";

	private final UserRepository users;

	public UserService(UserRepository users) {
		this.users = users;
	}

	/**
	 * The id of the user with this token subject, creating the user on first use.
	 * <p>
	 * Two first requests can arrive at once. Both may find no row, so both call
	 * {@code insertIfAbsent}; Postgres lets one insert and makes the other do nothing. Both then
	 * read the same row. The common case, a user who already exists, is a single SELECT.
	 */
	@Transactional
	public UUID findOrCreateIdBySubject(String authSubject) {
		return users.findByAuthSubject(authSubject)
			.map(User::getId)
			.orElseGet(() -> {
				users.insertIfAbsent(UUID.randomUUID(), authSubject, Instant.now());
				return users.findByAuthSubject(authSubject)
					.orElseThrow(() -> new IllegalStateException("User row missing right after insert"))
					.getId();
			});
	}

	@Transactional(readOnly = true)
	public UserProfile getProfile(UUID userId) {
		return UserProfile.from(load(userId));
	}

	/**
	 * Replaces the profile fields, but only if the client edited the version that is stored now.
	 * Two checks, for two situations:
	 * <ol>
	 * <li>The client read an older version (two browser tabs): compare versions up front.</li>
	 * <li>Another request saves between our read and our write (milliseconds apart): Hibernate's
	 * {@code WHERE version = ?} matches 0 rows when we flush, and it throws.</li>
	 * </ol>
	 * Both become 409 VERSION_CONFLICT.
	 */
	@Transactional
	public UserProfile updateProfile(UUID userId, ProfileUpdate update) {
		User user = load(userId);
		if (user.getVersion() != update.expectedVersion()) {
			throw new VersionConflictException(CONFLICT_DETAIL);
		}
		user.updateProfile(update.displayName(), update.birthYear(), update.city(), update.incomeBand(),
				update.riskComfort());
		try {
			// Write the UPDATE now rather than at commit, so a version clash surfaces here where we
			// can translate it, and so the returned snapshot has the new version and updatedAt.
			users.flush();
		}
		catch (OptimisticLockingFailureException ex) {
			throw new VersionConflictException(CONFLICT_DETAIL);
		}
		return UserProfile.from(user);
	}

	private User load(UUID userId) {
		return users.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
	}

}
