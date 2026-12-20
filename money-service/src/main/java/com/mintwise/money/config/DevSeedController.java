package com.mintwise.money.config;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import com.mintwise.common.error.ApiException;
import com.mintwise.money.identity.domain.CurrentUser;
import com.mintwise.money.transactions.domain.NewTransaction;
import com.mintwise.money.transactions.domain.TransactionService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /dev/seed-transactions}, dev profile only: fills the caller's account with about
 * three months of synthetic transactions, so the list and PATCH endpoints can be tried by hand.
 * <p>
 * Same safety rules as {@link DevTokenController}: the bean does not exist outside dev (a test
 * checks this). Unlike /dev/token it needs a token, because it seeds the user in that token.
 */
@RestController
@Profile("dev")
public class DevSeedController {

	/** Fixed, so every seed produces the same kind of data and bugs can be reproduced. */
	private static final long RANDOM_SEED = 42L;

	private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

	/** 409: refuses to seed twice, which would double every total. */
	static class AlreadySeededException extends ApiException {

		AlreadySeededException() {
			super(HttpStatus.CONFLICT, "ALREADY_SEEDED", "Already seeded",
					"This user already has transactions. Use a new subject to seed again.");
		}

	}

	public record SeedResponse(int inserted, LocalDate from, LocalDate to) {
	}

	private final CurrentUser currentUser;

	private final TransactionService transactionService;

	DevSeedController(CurrentUser currentUser, TransactionService transactionService) {
		this.currentUser = currentUser;
		this.transactionService = transactionService;
	}

	@PostMapping("/dev/seed-transactions")
	SeedResponse seed() {
		UUID userId = currentUser.id();
		if (transactionService.hasAny(userId)) {
			throw new AlreadySeededException();
		}
		LocalDate to = LocalDate.now(INDIA);
		LocalDate from = to.minusMonths(3).plusDays(1);
		List<NewTransaction> data = SyntheticTransactions.generate(from, to, new Random(RANDOM_SEED));
		int inserted = transactionService.importAll(userId, null, data);
		return new SeedResponse(inserted, from, to);
	}

}
