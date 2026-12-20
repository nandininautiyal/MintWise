package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.mintwise.money.identity.domain.UserService;
import com.mintwise.money.imports.domain.IdempotencyInProgressException;
import com.mintwise.money.imports.domain.ImportBatch;
import com.mintwise.money.imports.domain.ImportResult;
import com.mintwise.money.imports.domain.TransactionImportService;
import com.mintwise.money.transactions.domain.CategorySource;
import com.mintwise.money.transactions.domain.Direction;
import com.mintwise.money.transactions.domain.NewTransaction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/**
 * The same batch with the same idempotency key, sent by eight threads at the same moment (a retry
 * racing the original, or SQS delivering a message twice). Exactly one may do the import; every
 * other copy must get either 409 IDEMPOTENCY_IN_PROGRESS (it arrived while the import ran) or the
 * identical stored response (it arrived after the commit). Nothing else: in particular no
 * duplicate-key error from a second copy trying to store the key too.
 * <p>
 * Calls the service directly from several threads, each in its own transaction, like simultaneous
 * HTTP requests would (as UserCreationConcurrencyTest does). Five rounds, each with a new user,
 * so a race that happens only sometimes is still very likely to show up.
 * <p>
 * (@AutoConfigureMockMvc is unused here; it keeps this test's setup identical to the other
 * integration tests, so Spring reuses their application context and container.)
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class ImportConcurrencyTest {

	private static final int THREADS = 8;

	private static final int ROUNDS = 5;

	/** Big enough that the import takes a moment, so the copies really overlap. */
	private static final int ROWS = 300;

	@Autowired
	private TransactionImportService importService;

	@Autowired
	private UserService userService;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void simultaneousCopiesOfOneRequestImportTheBatchOnce() throws Exception {
		for (int round = 1; round <= ROUNDS; round++) {
			runOneRound(round);
		}
	}

	private void runOneRound(int round) throws Exception {
		UUID userId = userService.findOrCreateIdBySubject("import-race-" + UUID.randomUUID());
		String key = "statement-" + UUID.randomUUID() + ":1";
		ImportBatch batch = new ImportBatch(UUID.randomUUID(), 1, rows());

		CountDownLatch startTogether = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(THREADS);
		try {
			List<Future<ImportResult>> futures = new ArrayList<>();
			for (int i = 0; i < THREADS; i++) {
				futures.add(pool.submit(() -> {
					// Every thread waits here until all are ready, then they all go at once.
					startTogether.await();
					return importService.importBatch(userId, key, batch);
				}));
			}
			startTogether.countDown();

			List<ImportResult> results = new ArrayList<>();
			int inProgress = 0;
			for (Future<ImportResult> future : futures) {
				try {
					results.add(future.get(60, TimeUnit.SECONDS));
				}
				catch (ExecutionException ex) {
					// 409 is an allowed answer. Anything else (e.g. a duplicate-key error) fails the test.
					if (!(ex.getCause() instanceof IdempotencyInProgressException)) {
						throw new AssertionError("Round " + round + ": unexpected failure", ex.getCause());
					}
					inProgress++;
				}
			}

			assertThat(results).as("round %d: at least one copy succeeds", round).isNotEmpty();
			assertThat(results).as("round %d: every success is the one import's result", round)
				.containsOnly(new ImportResult(ROWS, ROWS, 0));
			assertThat(results.size() + inProgress).isEqualTo(THREADS);
			assertThat(count("SELECT count(*) FROM transactions WHERE user_id = ?", userId))
				.as("round %d: rows written", round)
				.isEqualTo(ROWS);
			assertThat(count("SELECT count(*) FROM idempotency_keys WHERE user_id = ?", userId))
				.as("round %d: stored keys", round)
				.isEqualTo(1);
		}
		finally {
			pool.shutdownNow();
		}
	}

	private static List<NewTransaction> rows() {
		List<NewTransaction> rows = new ArrayList<>();
		for (int i = 0; i < ROWS; i++) {
			rows.add(new NewTransaction(LocalDate.of(2026, 11, 30).minusDays(i), 100L * (i + 1), Direction.DEBIT,
					"UPI TEST MERCHANT", "Test", "OTHER", CategorySource.DICTIONARY));
		}
		return rows;
	}

	private long count(String sql, UUID userId) {
		return jdbc.sql(sql).param(userId).query(Long.class).single();
	}

}
