package com.mintwise.money.transactions.infra;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.mintwise.money.transactions.domain.MerchantOverrideView;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes {@code merchant_overrides}: "always put this merchant in this category".
 * <p>
 * Plain SQL with JdbcClient rather than a JPA entity, because the one thing we need is an
 * upsert, which JPA cannot express. {@code @Repository} makes it a bean and also translates
 * SQL errors into Spring's {@code DataAccessException} family.
 */
@Repository
public class MerchantOverrideRepository {

	private final JdbcClient jdbc;

	public MerchantOverrideRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Creates the rule, or replaces the category of the existing rule for this merchant.
	 * <p>
	 * {@code ON CONFLICT (user_id, merchant_key)}: if a row with this primary key already exists,
	 * Postgres runs the {@code DO UPDATE} instead of failing. {@code EXCLUDED} is the row we tried
	 * to insert. Check and write happen in one atomic statement, so two requests at once cannot
	 * both insert and crash on the primary key, as "SELECT, then INSERT or UPDATE" could.
	 */
	public void upsert(UUID userId, String merchantKey, String categoryCode, Instant now) {
		jdbc.sql("""
				INSERT INTO merchant_overrides (user_id, merchant_key, category_code, updated_at)
				VALUES (:userId, :merchantKey, :categoryCode, :now)
				ON CONFLICT (user_id, merchant_key)
				DO UPDATE SET category_code = EXCLUDED.category_code, updated_at = EXCLUDED.updated_at
				""")
			.param("userId", userId)
			.param("merchantKey", merchantKey)
			.param("categoryCode", categoryCode)
			// The Postgres driver maps OffsetDateTime to TIMESTAMPTZ; it has no mapping for Instant.
			.param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
			.update();
	}

	/** All of the user's rules, ordered by merchant key so the result is stable. */
	public List<MerchantOverrideView> findAllByUserId(UUID userId) {
		return jdbc.sql("""
				SELECT merchant_key, category_code
				FROM merchant_overrides
				WHERE user_id = :userId
				ORDER BY merchant_key
				""")
			.param("userId", userId)
			.query((rs, rowNum) -> new MerchantOverrideView(rs.getString("merchant_key"), rs.getString("category_code")))
			.list();
	}

}
