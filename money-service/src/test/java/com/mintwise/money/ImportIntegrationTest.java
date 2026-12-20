package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import com.jayway.jsonpath.JsonPath;
import com.mintwise.money.imports.domain.IdempotencyKeyCleanupJob;
import com.mintwise.money.imports.domain.IdempotencyService;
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

/**
 * Task 5: POST /internal/v1/transaction-imports (idempotency, batch limit, duplicate skipping) and
 * GET /internal/v1/merchant-overrides, against a real Postgres. Simultaneous requests with the
 * same key: ImportConcurrencyTest.
 * <p>
 * Each test gets a brand-new user, signed in with an internal-scope token whose subject is that
 * user, as ingestion-service will be (in dev).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class ImportIntegrationTest {

	private static final String IMPORTS = "/internal/v1/transaction-imports";

	private static final String OVERRIDES = "/internal/v1/merchant-overrides";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private DataSource dataSource;

	@Autowired
	private IdempotencyKeyCleanupJob cleanupJob;

	private String subject;

	private String internalToken;

	private UUID userId;

	private UUID statementId;

	@BeforeEach
	void signInAsNewUser() throws Exception {
		subject = "user-" + UUID.randomUUID();
		internalToken = DevTokens.internalToken(mockMvc, subject);
		String me = mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + internalToken))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		userId = UUID.fromString(JsonPath.read(me, "$.id"));
		statementId = UUID.randomUUID();
	}

	// ---- happy path and replay ----

	@Test
	void firstImportInsertsEveryRow() throws Exception {
		String body = batch(1, List.of(row(1, 48900, "UPI SWIGGY"), row(2, 12000, "UPI UBER INDIA"),
				row(3, 4000, "UPI CHAI POINT")));

		importBatch("key-1", body).andExpect(status().isOk())
			.andExpect(jsonPath("$.received").value(3))
			.andExpect(jsonPath("$.inserted").value(3))
			.andExpect(jsonPath("$.duplicates").value(0));

		assertThat(transactionCount()).isEqualTo(3);
		assertThat(jdbc.sql("SELECT count(*) FROM transactions WHERE user_id = ? AND statement_id = ?")
			.params(userId, statementId)
			.query(Long.class)
			.single()).as("rows carry the statement id").isEqualTo(3);
		assertThat(keyCount()).isEqualTo(1);
	}

	@Test
	void replayReturnsTheIdenticalResponseWithoutInserting() throws Exception {
		String body = batch(1, List.of(row(1, 48900, "UPI SWIGGY"), row(2, 12000, "UPI UBER INDIA")));
		String first = responseBody(importBatch("key-1", body).andExpect(status().isOk()));

		String replay = responseBody(importBatch("key-1", body).andExpect(status().isOk()));

		assertThat(replay).as("byte-identical response").isEqualTo(first);
		assertThat(transactionCount()).isEqualTo(2);
		assertThat(keyCount()).isEqualTo(1);
	}

	/** The parsed request is hashed, so spacing and key order in the JSON don't matter. */
	@Test
	void replayWithDifferentlyFormattedJsonIsStillAReplay() throws Exception {
		String compact = """
				{"statementId":"%s","batchNo":1,"transactions":[{"date":"2026-11-01","amountPaise":48900,\
				"direction":"DEBIT","description":"UPI SWIGGY","merchant":"Swiggy","category":"FOOD_DELIVERY",\
				"categorySource":"DICTIONARY"}]}""".formatted(statementId);
		String reordered = """
				{
				  "transactions": [ { "categorySource": "DICTIONARY", "category": "FOOD_DELIVERY",
				      "merchant": "Swiggy", "description": "UPI SWIGGY", "direction": "DEBIT",
				      "amountPaise": 48900, "date": "2026-11-01" } ],
				  "batchNo": 1,
				  "statementId": "%s"
				}""".formatted(statementId);
		String first = responseBody(importBatch("key-1", compact).andExpect(status().isOk()));

		String replay = responseBody(importBatch("key-1", reordered).andExpect(status().isOk()));

		assertThat(replay).isEqualTo(first);
		assertThat(transactionCount()).isEqualTo(1);
	}

	@Test
	void sameKeyWithADifferentBodyIs422() throws Exception {
		importBatch("key-1", batch(1, List.of(row(1, 48900, "UPI SWIGGY")))).andExpect(status().isOk());

		importBatch("key-1", batch(1, List.of(row(1, 99900, "UPI SWIGGY"))))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

		assertThat(transactionCount()).as("the second body was not imported").isEqualTo(1);
	}

	// ---- batch size ----

	@Test
	void moreThan500RowsIs413AndNothingIsStored() throws Exception {
		importBatch("key-1", batch(1, rows(501))).andExpect(status().isContentTooLarge())
			.andExpect(jsonPath("$.code").value("BATCH_TOO_LARGE"));

		assertThat(transactionCount()).isZero();
		assertThat(keyCount()).isZero();
	}

	@Test
	void exactly500RowsAreAccepted() throws Exception {
		importBatch("key-1", batch(1, rows(500))).andExpect(status().isOk())
			.andExpect(jsonPath("$.inserted").value(500));
	}

	// ---- duplicate rows ----

	@Test
	void overlappingBatchesSkipRowsAlreadyImported() throws Exception {
		// Two statements with overlapping dates: days 2 and 3 appear in both.
		importBatch("statement-a:1", batch(1, List.of(row(1, 100_00, "UPI A"), row(2, 200_00, "UPI B"),
				row(3, 300_00, "UPI C")))).andExpect(status().isOk());

		importBatch("statement-b:1", batch(1, List.of(row(2, 200_00, "UPI B"), row(3, 300_00, "upi  c"),
				row(4, 400_00, "UPI D"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.received").value(3))
			.andExpect(jsonPath("$.inserted").value(1))
			.andExpect(jsonPath("$.duplicates").value(2));

		assertThat(transactionCount()).isEqualTo(4);
	}

	@Test
	void identicalRowsWithinOneBatchAreAllInserted() throws Exception {
		// Two Rs 40 chais on the same day are two real purchases.
		importBatch("key-1", batch(1, List.of(row(5, 4000, "UPI CHAI POINT"), row(5, 4000, "UPI CHAI POINT"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.inserted").value(2));
	}

	// ---- errors that must not be stored ----

	@Test
	void anErrorIsNotStoredSoTheSameKeyCanBeRetriedWithAFixedBody() throws Exception {
		String unknownCategory = batch(1, List.of(row(1, 48900, "UPI SWIGGY", "NO_SUCH_CATEGORY")));
		importBatch("key-1", unknownCategory).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		assertThat(keyCount()).isZero();

		importBatch("key-1", batch(1, List.of(row(1, 48900, "UPI SWIGGY")))).andExpect(status().isOk())
			.andExpect(jsonPath("$.inserted").value(1));
	}

	@Test
	void theIdempotencyKeyHeaderIsRequiredAndLimitedTo100Characters() throws Exception {
		String body = batch(1, List.of(row(1, 48900, "UPI SWIGGY")));
		mockMvc.perform(post(IMPORTS).header(HttpHeaders.AUTHORIZATION, "Bearer " + internalToken)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

		importBatch("k".repeat(101), body).andExpect(status().isBadRequest());
		importBatch("   ", body).andExpect(status().isBadRequest());
		assertThat(transactionCount()).isZero();
	}

	@Test
	void invalidRowsAre400WithTheFieldsListed() throws Exception {
		String body = """
				{"statementId":"%s","batchNo":1,"transactions":[{"date":"2026-11-01","amountPaise":-5,
				"direction":"DEBIT","description":"","category":"FOOD_DELIVERY","categorySource":"DICTIONARY"}]}"""
			.formatted(statementId);

		importBatch("key-1", body).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[*].field").value(org.hamcrest.Matchers.containsInAnyOrder(
					"transactions[0].amountPaise", "transactions[0].description")));
	}

	// ---- the advisory lock ----

	/**
	 * Holds the key's advisory lock from a separate database connection, as a request still in
	 * progress would, and checks that a second request gets 409 at once instead of waiting.
	 */
	@Test
	void aKeyThatIsBeingProcessedIs409() throws Exception {
		String body = batch(1, List.of(row(1, 48900, "UPI SWIGGY")));
		try (Connection other = dataSource.getConnection()) {
			other.setAutoCommit(false);
			try (PreparedStatement lock = other.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
				lock.setLong(1, IdempotencyService.lockKey(userId, "key-1"));
				lock.execute();
			}

			importBatch("key-1", body).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IDEMPOTENCY_IN_PROGRESS"));
			// A different key is not blocked.
			importBatch("key-2", batch(2, List.of(row(2, 100_00, "UPI OTHER")))).andExpect(status().isOk());

			other.rollback(); // ends the transaction, which releases the lock
		}

		importBatch("key-1", body).andExpect(status().isOk()).andExpect(jsonPath("$.inserted").value(1));
	}

	// ---- security ----

	@Test
	void aUserTokenWithoutTheInternalScopeIs403() throws Exception {
		String userToken = DevTokens.userToken(mockMvc, subject);
		mockMvc.perform(post(IMPORTS).header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
			.header("Idempotency-Key", "key-1")
			.contentType(MediaType.APPLICATION_JSON)
			.content(batch(1, List.of(row(1, 48900, "UPI SWIGGY")))))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		mockMvc.perform(get(OVERRIDES).header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
			.andExpect(status().isForbidden());

		assertThat(transactionCount()).isZero();
	}

	// ---- merchant overrides ----

	@Test
	void merchantOverridesListsOnlyTheCallersRules() throws Exception {
		insertOverride(userId, "swiggy", "DINING_OUT");
		insertOverride(userId, "corner cafe", "FOOD_DELIVERY");
		UUID someoneElse = UUID.fromString(JsonPath.read(mockMvc
			.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION,
					"Bearer " + DevTokens.userToken(mockMvc, "user-" + UUID.randomUUID())))
			.andReturn()
			.getResponse()
			.getContentAsString(), "$.id"));
		insertOverride(someoneElse, "zomato", "GROCERIES");

		mockMvc.perform(get(OVERRIDES).header(HttpHeaders.AUTHORIZATION, "Bearer " + internalToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].merchantKey").value("corner cafe"))
			.andExpect(jsonPath("$.items[0].category").value("FOOD_DELIVERY"))
			.andExpect(jsonPath("$.items[1].merchantKey").value("swiggy"))
			.andExpect(jsonPath("$.items[1].category").value("DINING_OUT"));
	}

	@Test
	void merchantOverridesIsEmptyForANewUser() throws Exception {
		mockMvc.perform(get(OVERRIDES).header(HttpHeaders.AUTHORIZATION, "Bearer " + internalToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(0));
	}

	// ---- cleanup job ----

	@Test
	void cleanupDeletesOnlyExpiredKeys() {
		Instant now = Instant.now();
		insertKey("expired", now.minusSeconds(60));
		insertKey("still-valid", now.plusSeconds(3600));

		cleanupJob.deleteExpiredKeys();

		assertThat(jdbc.sql("SELECT idem_key FROM idempotency_keys WHERE user_id = ?")
			.param(userId)
			.query(String.class)
			.list()).containsExactly("still-valid");
	}

	// ---- helpers ----

	private ResultActions importBatch(String idempotencyKey, String body) throws Exception {
		return mockMvc.perform(post(IMPORTS).header(HttpHeaders.AUTHORIZATION, "Bearer " + internalToken)
			.header("Idempotency-Key", idempotencyKey)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private static String responseBody(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString();
	}

	private String batch(int batchNo, List<String> rows) {
		return """
				{"statementId":"%s","batchNo":%d,"transactions":[%s]}""".formatted(statementId, batchNo,
				String.join(",", rows));
	}

	/** n distinct rows, one per day going back from 2026-11-30. */
	private static List<String> rows(int n) {
		List<String> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			out.add(row(LocalDate.of(2026, 11, 30).minusDays(i), 100L * (i + 1), "UPI TEST MERCHANT", "OTHER"));
		}
		return out;
	}

	/** A synthetic debit on day {@code day} of November 2026. */
	private static String row(int day, long amountPaise, String description) {
		return row(LocalDate.of(2026, 11, day), amountPaise, description, "FOOD_DELIVERY");
	}

	private static String row(int day, long amountPaise, String description, String category) {
		return row(LocalDate.of(2026, 11, day), amountPaise, description, category);
	}

	private static String row(LocalDate date, long amountPaise, String description, String category) {
		return """
				{"date":"%s","amountPaise":%d,"direction":"DEBIT","description":"%s","merchant":"Test",\
				"category":"%s","categorySource":"DICTIONARY"}""".formatted(date, amountPaise, description, category);
	}

	private long transactionCount() {
		return jdbc.sql("SELECT count(*) FROM transactions WHERE user_id = ?").param(userId).query(Long.class).single();
	}

	private long keyCount() {
		return jdbc.sql("SELECT count(*) FROM idempotency_keys WHERE user_id = ?")
			.param(userId)
			.query(Long.class)
			.single();
	}

	private void insertOverride(UUID owner, String merchantKey, String category) {
		jdbc.sql("INSERT INTO merchant_overrides (user_id, merchant_key, category_code, updated_at) VALUES (?, ?, ?, now())")
			.params(owner, merchantKey, category)
			.update();
	}

	private void insertKey(String idemKey, Instant expiresAt) {
		jdbc.sql("""
				INSERT INTO idempotency_keys (user_id, idem_key, request_hash, response_status, response_body,
				                              created_at, expires_at)
				VALUES (?, ?, ?, 200, '{}'::jsonb, now(), ?)
				""")
			.params(userId, idemKey, "0".repeat(64), OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC))
			.update();
	}

}
