package com.mintwise.money.imports.infra;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import com.mintwise.money.imports.domain.StoredResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The {@code idempotency_keys} table and the advisory lock that guards it. Plain SQL with
 * JdbcClient: the advisory lock is a Postgres function, and the body is JSONB, neither of which
 * JPA handles simply.
 * <p>
 * JdbcClient joins the transaction that the service opened (Spring hands it the same database
 * connection), so the lock and the writes here belong to the import's one transaction.
 */
@Repository
public class IdempotencyKeyRepository {

	private final JdbcClient jdbc;

	public IdempotencyKeyRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Tries to take the transaction-scoped advisory lock with this number. Returns at once:
	 * true if we now hold it, false if another transaction does. Postgres releases it by itself
	 * when our transaction commits or rolls back.
	 */
	public boolean tryLock(long lockKey) {
		return jdbc.sql("SELECT pg_try_advisory_xact_lock(:key)").param("key", lockKey).query(Boolean.class).single();
	}

	/** The stored response for this key, if any. */
	public Optional<StoredResponse> find(UUID userId, String idemKey) {
		// response_body::text turns the JSONB value back into a JSON string.
		return jdbc.sql("""
				SELECT request_hash, response_status, response_body::text AS body
				FROM idempotency_keys
				WHERE user_id = :userId AND idem_key = :idemKey
				""")
			.param("userId", userId)
			.param("idemKey", idemKey)
			.query((rs, rowNum) -> new StoredResponse(rs.getString("request_hash"), rs.getInt("response_status"),
					rs.getString("body")))
			.optional();
	}

	/**
	 * Saves the response for this key. A plain INSERT: the caller holds the advisory lock and has
	 * just checked that no row exists, so a primary-key clash here would mean the lock is broken.
	 */
	public void insert(UUID userId, String idemKey, StoredResponse response, Instant createdAt, Instant expiresAt) {
		jdbc.sql("""
				INSERT INTO idempotency_keys (user_id, idem_key, request_hash, response_status, response_body,
				                              created_at, expires_at)
				VALUES (:userId, :idemKey, :requestHash, :status, CAST(:body AS jsonb), :createdAt, :expiresAt)
				""")
			.param("userId", userId)
			.param("idemKey", idemKey)
			.param("requestHash", response.requestHash())
			.param("status", response.status())
			.param("body", response.body())
			.param("createdAt", OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC))
			.param("expiresAt", OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC))
			.update();
	}

	/** Deletes every key that expired before {@code now}; uses index ix_idem_expires. */
	public int deleteExpired(Instant now) {
		return jdbc.sql("DELETE FROM idempotency_keys WHERE expires_at < :now")
			.param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
			.update();
	}

}
