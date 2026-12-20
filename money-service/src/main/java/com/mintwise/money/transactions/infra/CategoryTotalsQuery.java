package com.mintwise.money.transactions.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mintwise.money.transactions.domain.CategoryKind;
import com.mintwise.money.transactions.domain.CategoryTotal;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Totals per category for one month and its previous months, added up by Postgres.
 * <p>
 * Postgres reads only the user's rows in the window and sends back one row per category, instead
 * of us loading every transaction into Java.
 */
@Repository
public class CategoryTotalsQuery {

	/*
	 * How to read it:
	 * 1. "signed" (a CTE, a named sub-result) picks the user's rows in the window and gives each
	 *    amount a sign: + in the category's natural direction, − against it (a refund, a reversal).
	 * 2. GROUP BY puts the rows of each category in one bucket; SUM ... FILTER (WHERE ...) adds up
	 *    only the bucket's rows that match the condition, so one pass gives both the month total
	 *    and the previous-months total.
	 * The window starts at :previousStart, the first fully covered previous month (or at the month
	 * itself when none is covered). Dates use half-open ranges (>= start, < next start), so month
	 * lengths never matter.
	 */
	private static final String TOTALS_SQL = """
			WITH signed AS (
			  SELECT c.code, c.label, c.kind, t.txn_date,
			         CASE
			           WHEN c.kind = 'INCOME' AND t.direction = 'CREDIT' THEN  t.amount_paise
			           WHEN c.kind = 'INCOME'                            THEN -t.amount_paise
			           WHEN t.direction = 'DEBIT'                        THEN  t.amount_paise
			           ELSE                                                   -t.amount_paise
			         END AS signed_paise
			  FROM transactions t
			  JOIN categories c ON c.code = t.category_code
			  WHERE t.user_id = :userId
			    AND t.txn_date >= :previousStart
			    AND t.txn_date <  :nextMonthStart
			)
			SELECT code, label, kind,
			       COALESCE(SUM(signed_paise) FILTER (WHERE txn_date >= :monthStart), 0) AS month_paise,
			       COALESCE(SUM(signed_paise) FILTER (WHERE txn_date <  :monthStart), 0) AS previous_paise
			FROM signed
			GROUP BY code, label, kind
			ORDER BY code
			""";

	private final JdbcClient jdbc;

	public CategoryTotalsQuery(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The user's first transaction date ever. Reads one entry of index {@code ix_txn_user_date}
	 * (from its end, since the index is sorted newest first), not the whole history.
	 */
	public Optional<LocalDate> earliestTransactionDate(UUID userId) {
		return jdbc.sql("SELECT txn_date FROM transactions WHERE user_id = :userId ORDER BY txn_date LIMIT 1")
			.param("userId", userId)
			.query(LocalDate.class)
			.optional();
	}

	/**
	 * Net total per category for {@code month}, and for the {@code previousMonths} months just
	 * before it (0 to 3) added together.
	 */
	public List<CategoryTotal> forMonth(UUID userId, YearMonth month, int previousMonths) {
		LocalDate monthStart = month.atDay(1);
		return jdbc.sql(TOTALS_SQL)
			.param("userId", userId)
			.param("previousStart", monthStart.minusMonths(previousMonths))
			.param("monthStart", monthStart)
			.param("nextMonthStart", monthStart.plusMonths(1))
			.query(CategoryTotalsQuery::toTotal)
			.list();
	}

	/** SUM over BIGINT gives NUMERIC in Postgres; getLong converts it (amounts fit in a long). */
	private static CategoryTotal toTotal(ResultSet rs, int rowNum) throws SQLException {
		return new CategoryTotal(rs.getString("code"), rs.getString("label"),
				CategoryKind.valueOf(rs.getString("kind")), rs.getLong("month_paise"), rs.getLong("previous_paise"));
	}

}
