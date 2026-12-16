package com.mintwise.money.transactions.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mintwise.money.transactions.domain.CategorySource;
import com.mintwise.money.transactions.domain.Direction;
import com.mintwise.money.transactions.domain.PageCursor;
import com.mintwise.money.transactions.domain.TransactionFilter;
import com.mintwise.money.transactions.domain.TransactionView;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The transaction list, newest first, with keyset pagination.
 * <p>
 * Plain SQL because the filters are optional: each one present adds one {@code AND} line, which
 * is easy to read here and awkward in JPQL. Only fixed SQL text is concatenated; every value is
 * a bound parameter, so there is no SQL injection.
 */
@Repository
public class TransactionListQuery {

	private final JdbcClient jdbc;

	public TransactionListQuery(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Up to {@code limit} of the user's transactions, ordered by (txn_date DESC, id DESC), starting
	 * just after {@code after} if given.
	 * <p>
	 * {@code (txn_date, id) < (:afterDate, :afterId)} is a row comparison: "an earlier date, or
	 * the same date and a smaller id". It matches the order of index {@code ix_txn_user_date}
	 * exactly, so Postgres starts reading at the cursor and stops after {@code limit} rows, no
	 * matter how deep the page is.
	 */
	public List<TransactionView> find(UUID userId, TransactionFilter filter, PageCursor after, int limit) {
		StringBuilder sql = new StringBuilder("""
				SELECT id, txn_date, amount_paise, direction, description, merchant,
				       category_code, category_source, version
				FROM transactions
				WHERE user_id = :userId
				""");
		// LinkedHashMap keeps insertion order; only for readability when debugging.
		Map<String, Object> params = new LinkedHashMap<>();
		params.put("userId", userId);

		if (filter.from() != null) {
			sql.append("  AND txn_date >= :from\n");
			params.put("from", filter.from());
		}
		if (filter.to() != null) {
			sql.append("  AND txn_date <= :to\n");
			params.put("to", filter.to());
		}
		if (filter.categoryCode() != null) {
			sql.append("  AND category_code = :category\n");
			params.put("category", filter.categoryCode());
		}
		if (after != null) {
			sql.append("  AND (txn_date, id) < (:afterDate, :afterId)\n");
			params.put("afterDate", after.date());
			params.put("afterId", after.id());
		}
		sql.append("ORDER BY txn_date DESC, id DESC\nLIMIT :limit");
		params.put("limit", limit);

		return jdbc.sql(sql.toString()).params(params).query(TransactionListQuery::toView).list();
	}

	private static TransactionView toView(ResultSet rs, int rowNum) throws SQLException {
		return new TransactionView(rs.getObject("id", UUID.class), rs.getObject("txn_date", LocalDate.class),
				rs.getLong("amount_paise"), Direction.valueOf(rs.getString("direction")),
				rs.getString("description"), rs.getString("merchant"), rs.getString("category_code"),
				CategorySource.valueOf(rs.getString("category_source")), rs.getInt("version"));
	}

}
