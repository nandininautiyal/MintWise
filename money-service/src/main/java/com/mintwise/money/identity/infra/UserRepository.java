package com.mintwise.money.identity.infra;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.mintwise.money.identity.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Database access for {@code users}. Spring Data writes the implementation at startup:
 * {@code findByAuthSubject} becomes {@code SELECT ... WHERE auth_subject = ?} from its name alone,
 * and {@link JpaRepository} adds findById, save, flush and the rest.
 * <p>
 * Only {@code UserService} may use this; other features go through the service.
 */
public interface UserRepository extends JpaRepository<User, UUID> {

	Optional<User> findByAuthSubject(String authSubject);

	/**
	 * Creates the user unless a row with this subject already exists, in one atomic statement.
	 * If another transaction is inserting the same subject right now, Postgres makes this one wait
	 * for it on the unique index, then do nothing. No error, so no aborted transaction.
	 * <p>
	 * Plain SQL because JPA has no "insert if absent". {@code @Modifying} marks it as a write.
	 * @return 1 if this call created the row, 0 if it already existed
	 */
	@Modifying
	@Query(value = """
			INSERT INTO users (id, auth_subject, created_at, updated_at, version)
			VALUES (:id, :authSubject, :now, :now, 0)
			ON CONFLICT (auth_subject) DO NOTHING
			""", nativeQuery = true)
	int insertIfAbsent(@Param("id") UUID id, @Param("authSubject") String authSubject, @Param("now") Instant now);

}
