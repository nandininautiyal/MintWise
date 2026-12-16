package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Task 4: GET /api/v1/transactions (keyset pagination, filters) and PATCH /api/v1/transactions/{id}
 * (recategorise, optimistic locking, merchant overrides) against a real Postgres.
 * <p>
 * Each test gets a brand-new user. Rows are inserted with plain SQL, so each test controls exactly
 * the dates and merchants it needs.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class TransactionsIntegrationTest {

	private static final LocalDate NOV_10 = LocalDate.of(2026, 11, 10);

	private static final LocalDate NOV_20 = LocalDate.of(2026, 11, 20);

	private static final LocalDate NOV_30 = LocalDate.of(2026, 11, 30);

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

	// ---- GET: pagination ----

	@Test
	void paginationWalksThreePagesWithoutDuplicatesOrGaps() throws Exception {
		// 8 rows: 2 on the 30th, 3 on the 20th, 3 on the 10th. With limit 3, both page breaks fall
		// in the middle of a day, which is exactly where a date-only cursor would skip or repeat rows.
		for (LocalDate date : List.of(NOV_30, NOV_30, NOV_20, NOV_20, NOV_20, NOV_10, NOV_10, NOV_10)) {
			insert(userId, date, "FOOD_DELIVERY", "Swiggy");
		}
		// The order we expect, worked out by Postgres itself (it compares UUIDs differently from Java).
		List<String> expected = jdbc
			.sql("SELECT id::text FROM transactions WHERE user_id = ? ORDER BY txn_date DESC, id DESC")
			.param(userId)
			.query(String.class)
			.list();

		List<String> seen = new ArrayList<>();
		List<Integer> pageSizes = new ArrayList<>();
		String cursor = null;
		do {
			String url = "/api/v1/transactions?limit=3" + (cursor == null ? "" : "&cursor=" + cursor);
			String page = body(perform(get(url)).andExpect(status().isOk()));
			List<String> ids = JsonPath.read(page, "$.items[*].id");
			seen.addAll(ids);
			pageSizes.add(ids.size());
			cursor = JsonPath.read(page, "$.nextCursor");
		}
		while (cursor != null);

		assertThat(pageSizes).containsExactly(3, 3, 2);
		// Same ids, same order: so no duplicates, no gaps, newest first.
		assertThat(seen).containsExactlyElementsOf(expected);
	}

	@Test
	void pageThatFitsHasNoNextCursorAndShowsAllFields() throws Exception {
		UUID id = insert(userId, NOV_30, "FOOD_DELIVERY", "Swiggy");

		perform(get("/api/v1/transactions")).andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].id").value(id.toString()))
			.andExpect(jsonPath("$.items[0].date").value("2026-11-30"))
			.andExpect(jsonPath("$.items[0].amountPaise").value(48900))
			.andExpect(jsonPath("$.items[0].direction").value("DEBIT"))
			.andExpect(jsonPath("$.items[0].description").value("UPI SWIGGY"))
			.andExpect(jsonPath("$.items[0].merchant").value("Swiggy"))
			.andExpect(jsonPath("$.items[0].category").value("FOOD_DELIVERY"))
			.andExpect(jsonPath("$.items[0].categorySource").value("DICTIONARY"))
			.andExpect(jsonPath("$.items[0].version").value(0))
			.andExpect(jsonPath("$.nextCursor").value(nullValue()));
	}

	// ---- GET: filters ----

	@Test
	void dateFilterIncludesBothEnds() throws Exception {
		insert(userId, NOV_10, "GROCERIES", "BigBasket");
		UUID onFrom = insert(userId, NOV_20, "GROCERIES", "BigBasket");
		UUID onTo = insert(userId, NOV_30, "GROCERIES", "BigBasket");
		insert(userId, NOV_30.plusDays(1), "GROCERIES", "BigBasket");

		perform(get("/api/v1/transactions?from=2026-11-20&to=2026-11-30")).andExpect(status().isOk())
			.andExpect(jsonPath("$.items[*].id", contains(onTo.toString(), onFrom.toString())));
	}

	@Test
	void categoryFilterCombinesWithDatesAndPaging() throws Exception {
		UUID food1 = insert(userId, NOV_30, "FOOD_DELIVERY", "Zomato");
		insert(userId, NOV_30, "TRANSPORT", "Uber");
		UUID food2 = insert(userId, NOV_20, "FOOD_DELIVERY", "Swiggy");
		insert(userId, NOV_10, "FOOD_DELIVERY", "Swiggy"); // before "from"

		String first = body(perform(get("/api/v1/transactions?category=FOOD_DELIVERY&from=2026-11-15&limit=1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[*].id", contains(food1.toString()))));
		String cursor = JsonPath.read(first, "$.nextCursor");

		perform(get("/api/v1/transactions?category=FOOD_DELIVERY&from=2026-11-15&limit=1&cursor=" + cursor))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[*].id", contains(food2.toString())))
			.andExpect(jsonPath("$.nextCursor").value(nullValue()));
	}

	// ---- GET: bad input gives 400 ----

	@Test
	void fromAfterToGives400() throws Exception {
		expect400(get("/api/v1/transactions?from=2026-11-30&to=2026-11-01"));
	}

	@Test
	void unknownCategoryFilterGives400() throws Exception {
		expect400(get("/api/v1/transactions?category=CRYPTO"));
	}

	@Test
	void invalidCursorGives400() throws Exception {
		expect400(get("/api/v1/transactions?cursor=not-a-cursor"));
		// Valid Base64 of "2026-11-30|nonsense": decodes, but the id isn't a UUID.
		expect400(get("/api/v1/transactions?cursor=MjAyNi0xMS0zMHxub25zZW5zZQ"));
	}

	@Test
	void limitOutsideOneTo200Gives400() throws Exception {
		expect400(get("/api/v1/transactions?limit=0"));
		expect400(get("/api/v1/transactions?limit=201"));
	}

	@Test
	void badDateFormatGives400() throws Exception {
		expect400(get("/api/v1/transactions?from=30-11-2026"));
	}

	// ---- ownership ----

	@Test
	void otherUsersTransactionsAreNeitherListedNorChangeable() throws Exception {
		UUID mine = insert(userId, NOV_30, "FOOD_DELIVERY", "Swiggy");
		String otherToken = DevTokens.userToken(mockMvc, "user-" + UUID.randomUUID());

		mockMvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(0)));

		mockMvc
			.perform(patch("/api/v1/transactions/" + mine).header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"category\":\"DINING_OUT\",\"version\":0}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));

		assertThat(categoryOf(mine)).isEqualTo("FOOD_DELIVERY");
	}

	@Test
	void patchOnUnknownIdGives404() throws Exception {
		patchCategory(UUID.randomUUID(), "{\"category\":\"DINING_OUT\",\"version\":0}")
			.andExpect(status().isNotFound());
	}

	// ---- PATCH ----

	@Test
	void patchChangesCategoryMarksItUserAndBumpsVersion() throws Exception {
		UUID id = insert(userId, NOV_30, "FOOD_DELIVERY", "Swiggy");

		patchCategory(id, "{\"category\":\"DINING_OUT\",\"version\":0}").andExpect(status().isOk())
			.andExpect(jsonPath("$.category").value("DINING_OUT"))
			.andExpect(jsonPath("$.categorySource").value("USER"))
			.andExpect(jsonPath("$.version").value(1));

		assertThat(categoryOf(id)).isEqualTo("DINING_OUT");
		assertThat(overrideCount()).as("no override unless asked").isZero();
	}

	@Test
	void staleVersionGives409AndKeepsTheNewerCategory() throws Exception {
		UUID id = insert(userId, NOV_30, "FOOD_DELIVERY", "Swiggy");
		patchCategory(id, "{\"category\":\"DINING_OUT\",\"version\":0}").andExpect(status().isOk()); // now 1

		// A second tab still showing version 0.
		patchCategory(id, "{\"category\":\"GROCERIES\",\"version\":0}").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

		assertThat(categoryOf(id)).isEqualTo("DINING_OUT");
	}

	@Test
	void unknownCategoryOnPatchGives400NotADatabaseError() throws Exception {
		UUID id = insert(userId, NOV_30, "FOOD_DELIVERY", "Swiggy");

		patchCategory(id, "{\"category\":\"CRYPTO\",\"version\":0}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.detail").value("Unknown category: CRYPTO"));
	}

	@Test
	void missingCategoryOrVersionGives400() throws Exception {
		UUID id = insert(userId, NOV_30, "FOOD_DELIVERY", "Swiggy");

		patchCategory(id, "{}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("category", "version")));
	}

	// ---- PATCH: merchant overrides ----

	@Test
	void rememberForMerchantCreatesTheOverrideThenUpdatesIt() throws Exception {
		UUID first = insert(userId, NOV_30, "FOOD_DELIVERY", " Swiggy ");
		UUID second = insert(userId, NOV_20, "FOOD_DELIVERY", "SWIGGY");

		patchCategory(first, "{\"category\":\"DINING_OUT\",\"version\":0,\"rememberForMerchant\":true}")
			.andExpect(status().isOk());
		assertThat(overrideCount()).isEqualTo(1);
		assertThat(overrideCategory("swiggy")).isEqualTo("DINING_OUT");

		// Same merchant under different spelling: the same rule is updated, not a second one added.
		patchCategory(second, "{\"category\":\"GROCERIES\",\"version\":0,\"rememberForMerchant\":true}")
			.andExpect(status().isOk());
		assertThat(overrideCount()).isEqualTo(1);
		assertThat(overrideCategory("swiggy")).isEqualTo("GROCERIES");
	}

	@Test
	void rememberForMerchantWithoutMerchantGives400AndChangesNothing() throws Exception {
		UUID id = insert(userId, NOV_30, "TRANSFERS", null);

		patchCategory(id, "{\"category\":\"RENT\",\"version\":0,\"rememberForMerchant\":true}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

		assertThat(categoryOf(id)).isEqualTo("TRANSFERS");
		assertThat(overrideCount()).isZero();
	}

	// ---- helpers ----

	private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private ResultActions patchCategory(UUID id, String json) throws Exception {
		return perform(patch("/api/v1/transactions/" + id).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private void expect400(MockHttpServletRequestBuilder request) throws Exception {
		perform(request).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	private static String body(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString();
	}

	/** One Rs 489 debit for the user, straight into the table. Returns its id. */
	private UUID insert(UUID owner, LocalDate date, String category, String merchant) {
		UUID id = UUID.randomUUID();
		OffsetDateTime now = OffsetDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
		jdbc.sql("""
				INSERT INTO transactions (id, user_id, txn_date, amount_paise, direction, description, merchant,
				                          category_code, category_source, dedup_hash, created_at, updated_at)
				VALUES (?, ?, ?, 48900, 'DEBIT', 'UPI SWIGGY', ?, ?, 'DICTIONARY', ?, ?, ?)
				""")
			.params(id, owner, date, merchant, category, hashFor(id), now, now)
			.update();
		return id;
	}

	/** Any unique 64-character value will do for the hash here. */
	private static String hashFor(UUID id) {
		String hex = id.toString().replace("-", "");
		return hex + hex;
	}

	private String categoryOf(UUID id) {
		return jdbc.sql("SELECT category_code FROM transactions WHERE id = ?").param(id).query(String.class).single();
	}

	private long overrideCount() {
		return jdbc.sql("SELECT count(*) FROM merchant_overrides WHERE user_id = ?")
			.param(userId)
			.query(Long.class)
			.single();
	}

	private String overrideCategory(String merchantKey) {
		return jdbc.sql("SELECT category_code FROM merchant_overrides WHERE user_id = ? AND merchant_key = ?")
			.params(userId, merchantKey)
			.query(String.class)
			.single();
	}

}
