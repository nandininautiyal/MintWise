package com.mintwise.money;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.mintwise.money.config.ClockConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Task 6: GET /api/v1/spending/summary against a real Postgres.
 * <p>
 * Each test gets a brand-new user and inserts its rows with plain SQL. Amounts are written as
 * rupees × 100 (paise), so {@code rs(3_000)} is Rs 3,000 = 300,000 paise. Every expected number is
 * worked out in a comment next to its assertion.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class SpendingSummaryIntegrationTest {

	private static final String NOVEMBER = "/api/v1/spending/summary?month=2026-11";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcClient jdbc;

	private String token;

	private UUID userId;

	@BeforeEach
	void signInAsNewUser() throws Exception {
		token = DevTokens.userToken(mockMvc, "user-" + UUID.randomUUID());
		userId = UUID.fromString(JsonPath.read(body(perform(get("/api/v1/me"))), "$.id"));
	}

	/**
	 * November 2026, with August to October as the 3 previous months.
	 *
	 * <pre>
	 * November                                   net (paise)
	 *   Salary         CREDIT Rs 80,000           8,000,000   income
	 *   Rent           DEBIT  Rs 20,000           2,000,000   spend
	 *   Food delivery  DEBIT  Rs 3,000 + 1,500,
	 *                  CREDIT Rs 500 (refund)       400,000   spend
	 *   Shopping       DEBIT  Rs 5,000,
	 *                  CREDIT Rs 2,000 (refund)     300,000   spend
	 *   Investments    DEBIT  Rs 10,000           1,000,000   transfer (saved)
	 *   Transfers      DEBIT  Rs 2,000              200,000   transfer (reduces savings)
	 *
	 * Previous months      Aug        Sep        Oct        sum
	 *   Rent           2,000,000  2,000,000  2,000,000  6,000,000
	 *   Food delivery    300,000    400,000    200,000    900,000
	 *   Shopping               -          -    100,000    100,000
	 *   Entertainment          -    150,000          -    150,000
	 * Outside the window, must be ignored: Rs 9,999 Food delivery on 31 Jul and on 1 Dec.
	 * The user's history starts on 31 July (that row), before 1 August, so August to October are
	 * all fully covered and averages divide by 3.
	 * </pre>
	 */
	@Test
	void handComputedNovember() throws Exception {
		insert("2026-11-01", rs(80_000), "CREDIT", "SALARY");
		insert("2026-11-05", rs(20_000), "DEBIT", "RENT");
		insert("2026-11-10", rs(3_000), "DEBIT", "FOOD_DELIVERY");
		insert("2026-11-20", rs(1_500), "DEBIT", "FOOD_DELIVERY");
		insert("2026-11-21", rs(500), "CREDIT", "FOOD_DELIVERY");
		insert("2026-11-12", rs(5_000), "DEBIT", "SHOPPING");
		insert("2026-11-25", rs(2_000), "CREDIT", "SHOPPING");
		insert("2026-11-07", rs(10_000), "DEBIT", "INVESTMENTS");
		insert("2026-11-15", rs(2_000), "DEBIT", "TRANSFERS");

		insert("2026-08-01", rs(3_000), "DEBIT", "FOOD_DELIVERY"); // first day of the window
		insert("2026-08-05", rs(20_000), "DEBIT", "RENT");
		insert("2026-09-05", rs(20_000), "DEBIT", "RENT");
		insert("2026-09-14", rs(4_000), "DEBIT", "FOOD_DELIVERY");
		insert("2026-09-20", rs(1_500), "DEBIT", "ENTERTAINMENT");
		insert("2026-10-05", rs(20_000), "DEBIT", "RENT");
		insert("2026-10-18", rs(2_000), "DEBIT", "FOOD_DELIVERY");
		insert("2026-10-31", rs(1_000), "DEBIT", "SHOPPING"); // last day before the month

		insert("2026-07-31", rs(9_999), "DEBIT", "FOOD_DELIVERY"); // a day too early
		insert("2026-12-01", rs(9_999), "DEBIT", "FOOD_DELIVERY"); // a day too late

		perform(get(NOVEMBER)).andExpect(status().isOk())
			.andExpect(jsonPath("$.month").value("2026-11"))
			.andExpect(jsonPath("$.totalIncomePaise").value(8_000_000))
			// spend = Rent 2,000,000 + Food 400,000 + Shopping 300,000 (refunds already subtracted)
			.andExpect(jsonPath("$.totalSpendPaise").value(2_700_000))
			// transfers = Investments 1,000,000 + Transfers 200,000; not part of spend
			.andExpect(jsonPath("$.totalTransfersPaise").value(1_200_000))
			// (8,000,000 - 2,700,000 - 200,000) / 8,000,000 = 5,100,000 / 8,000,000 = 0.6375
			.andExpect(jsonPath("$.savingsRateBps").value(6375))
			.andExpect(jsonPath("$.previousMonthsWithData").value(3))

			// Largest first.
			.andExpect(jsonPath("$.spendByCategory", hasSize(4)))
			// Rent: avg 6,000,000 / 3 = 2,000,000; no change
			.andExpect(jsonPath("$.spendByCategory[0].code").value("RENT"))
			.andExpect(jsonPath("$.spendByCategory[0].label").value("Rent"))
			.andExpect(jsonPath("$.spendByCategory[0].amountPaise").value(2_000_000))
			.andExpect(jsonPath("$.spendByCategory[0].previousAveragePaise").value(2_000_000))
			.andExpect(jsonPath("$.spendByCategory[0].changeVsAverageBps").value(0))
			// Food: avg 900,000 / 3 = 300,000; (400,000 - 300,000) / 300,000 = 0.3333 -> 3333
			.andExpect(jsonPath("$.spendByCategory[1].code").value("FOOD_DELIVERY"))
			.andExpect(jsonPath("$.spendByCategory[1].label").value("Food delivery"))
			.andExpect(jsonPath("$.spendByCategory[1].amountPaise").value(400_000))
			.andExpect(jsonPath("$.spendByCategory[1].previousAveragePaise").value(300_000))
			.andExpect(jsonPath("$.spendByCategory[1].changeVsAverageBps").value(3333))
			// Shopping: avg 100,000 / 3 = 33,333.33 -> 33,333;
			// change from the exact sum: (3 x 300,000 - 100,000) / 100,000 = 8 -> 80000 (+800%)
			.andExpect(jsonPath("$.spendByCategory[2].code").value("SHOPPING"))
			.andExpect(jsonPath("$.spendByCategory[2].amountPaise").value(300_000))
			.andExpect(jsonPath("$.spendByCategory[2].previousAveragePaise").value(33_333))
			.andExpect(jsonPath("$.spendByCategory[2].changeVsAverageBps").value(80_000))
			// Entertainment: nothing in November; avg 150,000 / 3 = 50,000; (0 - 50,000) / 50,000 = -100%
			.andExpect(jsonPath("$.spendByCategory[3].code").value("ENTERTAINMENT"))
			.andExpect(jsonPath("$.spendByCategory[3].amountPaise").value(0))
			.andExpect(jsonPath("$.spendByCategory[3].previousAveragePaise").value(50_000))
			.andExpect(jsonPath("$.spendByCategory[3].changeVsAverageBps").value(-10_000))

			// Transfers, listed apart from spend. No history: avg 0, change can't be computed.
			.andExpect(jsonPath("$.transfersByCategory", hasSize(2)))
			.andExpect(jsonPath("$.transfersByCategory[0].code").value("INVESTMENTS"))
			.andExpect(jsonPath("$.transfersByCategory[0].label").value("Investments"))
			.andExpect(jsonPath("$.transfersByCategory[0].amountPaise").value(1_000_000))
			.andExpect(jsonPath("$.transfersByCategory[0].previousAveragePaise").value(0))
			.andExpect(jsonPath("$.transfersByCategory[0].changeVsAverageBps").value(nullValue()))
			.andExpect(jsonPath("$.transfersByCategory[1].code").value("TRANSFERS"))
			.andExpect(jsonPath("$.transfersByCategory[1].amountPaise").value(200_000));
	}

	@Test
	void monthWithoutIncomeHasNoSavingsRate() throws Exception {
		insert("2026-11-05", rs(1_000), "DEBIT", "GROCERIES");

		perform(get(NOVEMBER)).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalIncomePaise").value(0))
			.andExpect(jsonPath("$.totalSpendPaise").value(100_000))
			.andExpect(jsonPath("$.savingsRateBps").value(nullValue()));
	}

	@Test
	void monthWithNoDataIsAllZeros() throws Exception {
		perform(get(NOVEMBER)).andExpect(status().isOk())
			.andExpect(jsonPath("$.month").value("2026-11"))
			.andExpect(jsonPath("$.totalIncomePaise").value(0))
			.andExpect(jsonPath("$.totalSpendPaise").value(0))
			.andExpect(jsonPath("$.totalTransfersPaise").value(0))
			.andExpect(jsonPath("$.savingsRateBps").value(nullValue()))
			.andExpect(jsonPath("$.previousMonthsWithData").value(0))
			.andExpect(jsonPath("$.spendByCategory", hasSize(0)))
			.andExpect(jsonPath("$.transfersByCategory", hasSize(0)));
	}

	/**
	 * A Rs 5,000 purchase on 1 October, refunded Rs 3,500 in November. A refund counts in the month
	 * of its own date, so November's Shopping is -350,000: shown as it is, not hidden.
	 * History starts on 1 October, so October is fully covered (1 month).
	 */
	@Test
	void refundsReduceTheirCategoryInTheMonthTheyArrive() throws Exception {
		insert("2026-11-01", rs(50_000), "CREDIT", "SALARY");
		insert("2026-11-10", rs(1_000), "DEBIT", "GROCERIES");
		insert("2026-10-01", rs(5_000), "DEBIT", "SHOPPING");
		insert("2026-11-15", rs(3_500), "CREDIT", "SHOPPING");

		perform(get(NOVEMBER)).andExpect(status().isOk())
			// spend = Groceries 100,000 + Shopping -350,000
			.andExpect(jsonPath("$.totalSpendPaise").value(-250_000))
			// (5,000,000 - (-250,000)) / 5,000,000 = 1.05: the refund put money back
			.andExpect(jsonPath("$.savingsRateBps").value(10_500))
			// Groceries 100,000 first, then Shopping -350,000
			.andExpect(jsonPath("$.spendByCategory[1].code").value("SHOPPING"))
			.andExpect(jsonPath("$.spendByCategory[1].amountPaise").value(-350_000))
			// only October is covered: avg 500,000 / 1; (-350,000 - 500,000) / 500,000 = -1.7
			.andExpect(jsonPath("$.spendByCategory[1].previousAveragePaise").value(500_000))
			.andExpect(jsonPath("$.spendByCategory[1].changeVsAverageBps").value(-17_000));
	}

	/**
	 * A new user whose history starts exactly on 1 October: October is fully covered ("on or
	 * before the first day"), August and September are not, so averages divide by 1, not 3.
	 */
	@Test
	void historyStartingOnTheFirstCoversThatMonth() throws Exception {
		insert("2026-10-01", rs(2_000), "DEBIT", "FOOD_DELIVERY");
		insert("2026-11-12", rs(3_000), "DEBIT", "FOOD_DELIVERY");
		insert("2026-11-13", rs(1_000), "DEBIT", "GROCERIES");

		perform(get(NOVEMBER)).andExpect(status().isOk())
			.andExpect(jsonPath("$.previousMonthsWithData").value(1))
			// Food: avg 200,000 / 1 = 200,000; (300,000 - 200,000) / 200,000 = 0.5
			.andExpect(jsonPath("$.spendByCategory[0].code").value("FOOD_DELIVERY"))
			.andExpect(jsonPath("$.spendByCategory[0].previousAveragePaise").value(200_000))
			.andExpect(jsonPath("$.spendByCategory[0].changeVsAverageBps").value(5_000))
			// Groceries: October had data, but no groceries: avg 0, change can't be computed
			.andExpect(jsonPath("$.spendByCategory[1].code").value("GROCERIES"))
			.andExpect(jsonPath("$.spendByCategory[1].previousAveragePaise").value(0))
			.andExpect(jsonPath("$.spendByCategory[1].changeVsAverageBps").value(nullValue()));
	}

	/**
	 * The seed-data case: statements start on 22 September. September is only partly covered, so
	 * it is left out of both the sum and the divisor; only October counts.
	 *
	 * <pre>
	 *                  Sep (partial, ignored)   Oct        Nov
	 *   Rent           - (paid on the 1st)      2,200,000  2,200,000
	 *   Food delivery  100,000                  200,000    300,000
	 *   Entertainment  50,000                   -          -
	 * </pre>
	 * Counting September would give Rent an average of 2,200,000 / 2 = 1,100,000 and +100%.
	 */
	@Test
	void partlyCoveredPreviousMonthIsIgnored() throws Exception {
		insert("2026-09-22", rs(500), "DEBIT", "ENTERTAINMENT"); // first transaction ever
		insert("2026-09-25", rs(1_000), "DEBIT", "FOOD_DELIVERY");
		insert("2026-10-01", rs(22_000), "DEBIT", "RENT");
		insert("2026-10-15", rs(2_000), "DEBIT", "FOOD_DELIVERY");
		insert("2026-11-01", rs(22_000), "DEBIT", "RENT");
		insert("2026-11-15", rs(3_000), "DEBIT", "FOOD_DELIVERY");

		perform(get(NOVEMBER)).andExpect(status().isOk())
			.andExpect(jsonPath("$.previousMonthsWithData").value(1))
			// Entertainment had activity only in September, which doesn't count: not listed
			.andExpect(jsonPath("$.spendByCategory", hasSize(2)))
			// Rent: same amount every month -> avg 2,200,000 / 1, change 0
			.andExpect(jsonPath("$.spendByCategory[0].code").value("RENT"))
			.andExpect(jsonPath("$.spendByCategory[0].amountPaise").value(2_200_000))
			.andExpect(jsonPath("$.spendByCategory[0].previousAveragePaise").value(2_200_000))
			.andExpect(jsonPath("$.spendByCategory[0].changeVsAverageBps").value(0))
			// Food: September's 100,000 is not in the sum: avg 200,000 / 1;
			// (300,000 - 200,000) / 200,000 = 0.5
			.andExpect(jsonPath("$.spendByCategory[1].code").value("FOOD_DELIVERY"))
			.andExpect(jsonPath("$.spendByCategory[1].previousAveragePaise").value(200_000))
			.andExpect(jsonPath("$.spendByCategory[1].changeVsAverageBps").value(5_000));
	}

	@Test
	void noPreviousMonthsMeansNoAverages() throws Exception {
		insert("2026-11-12", rs(3_000), "DEBIT", "FOOD_DELIVERY");

		perform(get(NOVEMBER)).andExpect(status().isOk())
			.andExpect(jsonPath("$.previousMonthsWithData").value(0))
			.andExpect(jsonPath("$.spendByCategory[0].previousAveragePaise").value(nullValue()))
			.andExpect(jsonPath("$.spendByCategory[0].changeVsAverageBps").value(nullValue()));
	}

	@Test
	void otherUsersDataDoesNotLeakIn() throws Exception {
		insert("2026-11-01", rs(40_000), "CREDIT", "SALARY");
		insert("2026-11-05", rs(10_000), "DEBIT", "RENT");
		// Someone else, with big amounts in the same month and in every previous month.
		String otherToken = DevTokens.userToken(mockMvc, "user-" + UUID.randomUUID());
		UUID other = UUID.fromString(JsonPath.read(body(mockMvc
			.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))), "$.id"));
		for (String date : new String[] { "2026-08-10", "2026-09-10", "2026-10-10", "2026-11-10" }) {
			insert(other, date, rs(99_000), "CREDIT", "SALARY");
			insert(other, date, rs(55_000), "DEBIT", "RENT");
			insert(other, date, rs(11_000), "DEBIT", "TRANSFERS");
		}

		perform(get(NOVEMBER)).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalIncomePaise").value(4_000_000))
			.andExpect(jsonPath("$.totalSpendPaise").value(1_000_000))
			.andExpect(jsonPath("$.totalTransfersPaise").value(0))
			// (4,000,000 - 1,000,000) / 4,000,000 = 0.75
			.andExpect(jsonPath("$.savingsRateBps").value(7_500))
			// our history starts on 1 November; the other user's August to October don't count
			.andExpect(jsonPath("$.previousMonthsWithData").value(0))
			.andExpect(jsonPath("$.spendByCategory", hasSize(1)))
			.andExpect(jsonPath("$.transfersByCategory", hasSize(0)));
	}

	// ---- bad input ----

	@Test
	void missingMonthGives400() throws Exception {
		expect400(get("/api/v1/spending/summary"));
	}

	@Test
	void badlyFormattedMonthGives400() throws Exception {
		for (String month : new String[] { "2026-13", "2026-1", "11-2026", "2026-11-01", "nov" }) {
			expect400(get("/api/v1/spending/summary?month=" + month));
		}
	}

	@Test
	void futureMonthGives400() throws Exception {
		YearMonth next = YearMonth.now(ClockConfig.INDIA).plusMonths(1);
		expect400(get("/api/v1/spending/summary?month=" + next));
	}

	@Test
	void withoutTokenGives401() throws Exception {
		mockMvc.perform(get(NOVEMBER)).andExpect(status().isUnauthorized());
	}

	// ---- helpers ----

	private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private void expect400(MockHttpServletRequestBuilder request) throws Exception {
		perform(request).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	private static String body(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString();
	}

	/** Rupees to paise, so the fixture reads in rupees. */
	private static long rs(long rupees) {
		return rupees * 100;
	}

	private void insert(String date, long amountPaise, String direction, String category) {
		insert(userId, date, amountPaise, direction, category);
	}

	/** One synthetic transaction, straight into the table. */
	private void insert(UUID owner, String date, long amountPaise, String direction, String category) {
		UUID id = UUID.randomUUID();
		OffsetDateTime now = OffsetDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
		jdbc.sql("""
				INSERT INTO transactions (id, user_id, txn_date, amount_paise, direction, description, merchant,
				                          category_code, category_source, dedup_hash, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, 'SYNTHETIC', NULL, ?, 'DICTIONARY', ?, ?, ?)
				""")
			.params(id, owner, LocalDate.parse(date), amountPaise, direction, category,
					id.toString().replace("-", "") + "0".repeat(32), now, now)
			.update();
	}

}
