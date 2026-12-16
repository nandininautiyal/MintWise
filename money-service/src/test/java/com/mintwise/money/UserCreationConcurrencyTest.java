package com.mintwise.money;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.mintwise.money.identity.domain.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/**
 * Two (here: eight) first requests for the same new user at the same moment must create exactly
 * one users row, and all of them must get its id. Calls the service directly from several threads,
 * each in its own transaction, like simultaneous HTTP requests would.
 * <p>
 * (@AutoConfigureMockMvc is unused here; it makes this test's setup identical to the other
 * integration tests, so Spring reuses their application context and container.)
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({ "dev", "test" })
class UserCreationConcurrencyTest {

	private static final int THREADS = 8;

	@Autowired
	private UserService userService;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void simultaneousFirstRequestsCreateOneUser() throws Exception {
		String subject = "race-" + UUID.randomUUID();
		CountDownLatch startTogether = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(THREADS);
		try {
			List<Future<UUID>> results = new ArrayList<>();
			for (int i = 0; i < THREADS; i++) {
				results.add(pool.submit(() -> {
					// Every thread waits here until all are ready, then they all go at once.
					startTogether.await();
					return userService.findOrCreateIdBySubject(subject);
				}));
			}
			startTogether.countDown();

			Set<UUID> ids = new HashSet<>();
			for (Future<UUID> result : results) {
				// get() rethrows any exception from the thread, e.g. a duplicate-key error.
				ids.add(result.get(30, TimeUnit.SECONDS));
			}

			assertThat(ids).as("every caller gets the same user id").hasSize(1);
			assertThat(countUsersWithSubject(subject)).as("rows in users").isEqualTo(1);
		}
		finally {
			pool.shutdownNow();
		}
	}

	private long countUsersWithSubject(String subject) {
		return jdbc.sql("SELECT count(*) FROM users WHERE auth_subject = ?")
			.param(subject)
			.query(Long.class)
			.single();
	}

}
