package com.mintwise.money.transactions.infra;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.mintwise.money.transactions.domain.NewTransaction;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Inserts many transactions at once, silently skipping ones we already have.
 * <p>
 * Plain SQL with JdbcClient rather than JPA, for two reasons (LLD Section 2):
 * <ul>
 * <li>{@code ON CONFLICT (user_id, dedup_hash) DO NOTHING}: a row whose hash already exists for
 * this user is skipped instead of failing the whole batch. JPA has no way to say this.</li>
 * <li>JDBC batching: all rows go to Postgres in one round trip, not one INSERT call each.</li>
 * </ul>
 */
@Repository
public class TransactionBulkWriter {

	private static final String INSERT = """
			INSERT INTO transactions (id, user_id, txn_date, amount_paise, direction, description, merchant,
			                          category_code, category_source, statement_id, dedup_hash,
			                          created_at, updated_at, version)
			VALUES (:id, :userId, :date, :amountPaise, :direction, :description, :merchant,
			        :categoryCode, :categorySource, :statementId, :dedupHash,
			        :now, :now, 0)
			ON CONFLICT (user_id, dedup_hash) DO NOTHING
			""";

	private final JdbcClient jdbc;

	public TransactionBulkWriter(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Inserts the rows in one JDBC batch.
	 * <p>
	 * For each statement in a batch, the driver reports how many rows it changed: 1 if the row
	 * was inserted, 0 if {@code ON CONFLICT} skipped it. Adding them up gives the rows actually
	 * inserted. (This relies on the Postgres driver's default; its {@code reWriteBatchedInserts}
	 * option would merge the statements and report "unknown" instead. The import tests would
	 * catch that.)
	 * @param dedupHashes one per row, same order
	 * @param statementId may be null (dev seed data has no statement)
	 * @return how many rows were inserted
	 */
	public int insertIgnoringDuplicates(UUID userId, UUID statementId, List<NewTransaction> rows,
			List<String> dedupHashes, Instant now) {
		if (rows.isEmpty()) {
			return 0;
		}
		// The Postgres driver maps OffsetDateTime to TIMESTAMPTZ; it has no mapping for Instant.
		OffsetDateTime timestamp = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
		JdbcClient.BatchSpec batch = jdbc.sql(INSERT).batch();
		for (int i = 0; i < rows.size(); i++) {
			NewTransaction row = rows.get(i);
			String dedupHash = dedupHashes.get(i);
			batch.entry(entry -> entry.param("id", UUID.randomUUID())
				.param("userId", userId)
				.param("date", row.date())
				.param("amountPaise", row.amountPaise())
				.param("direction", row.direction().name())
				.param("description", row.description())
				// Nullable columns: name the SQL type, because a bare null carries none.
				.param("merchant", row.merchant(), Types.VARCHAR)
				.param("categoryCode", row.categoryCode())
				.param("categorySource", row.categorySource().name())
				.param("statementId", statementId, Types.OTHER)
				.param("dedupHash", dedupHash)
				.param("now", timestamp));
		}
		int inserted = 0;
		for (int count : batch.update()) {
			inserted += count;
		}
		return inserted;
	}

}
