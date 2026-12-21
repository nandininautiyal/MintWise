package com.mintwise.money.goals.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mintwise.money.goals.domain.Goal;
import com.mintwise.money.goals.domain.GoalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Access to {@code goals}. Every read takes the user id, so one user can never load another
 * user's goal: use these methods, never the inherited {@code findById}.
 * <p>
 * Spring Data writes the SQL from the method name ("derived queries"): for example
 * {@code findByUserIdAndStatusNot...OrderBy...} becomes
 * {@code WHERE user_id = ? AND status <> ? ORDER BY target_date, created_at}.
 */
public interface GoalRepository extends JpaRepository<Goal, UUID> {

	Optional<Goal> findByIdAndUserId(UUID id, UUID userId);

	List<Goal> findByUserIdAndStatusNotOrderByTargetDateAscCreatedAtAsc(UUID userId, GoalStatus status);

}
