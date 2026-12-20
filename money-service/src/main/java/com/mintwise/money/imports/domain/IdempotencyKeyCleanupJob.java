package com.mintwise.money.imports.domain;

import java.time.Instant;

import com.mintwise.money.imports.infra.IdempotencyKeyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes expired idempotency keys once a day, so the table does not grow for ever.
 * <p>
 * {@code @Scheduled} runs the method on Spring's scheduler thread; it needs
 * {@code @EnableScheduling} (in {@code config.SchedulingConfig}). The cron expression reads
 * "second 0, minute 30, hour 3, every day", in India time, when traffic is lowest. It can be
 * changed with the property {@code mintwise.idempotency.cleanup-cron}.
 * <p>
 * With several instances of the service, each one runs this. That is harmless: a DELETE of
 * already-deleted rows deletes nothing.
 */
@Component
public class IdempotencyKeyCleanupJob {

	private static final Logger log = LoggerFactory.getLogger(IdempotencyKeyCleanupJob.class);

	private final IdempotencyKeyRepository keys;

	public IdempotencyKeyCleanupJob(IdempotencyKeyRepository keys) {
		this.keys = keys;
	}

	/** One DELETE statement, so it needs no explicit transaction: it commits on its own. */
	@Scheduled(cron = "${mintwise.idempotency.cleanup-cron:0 30 3 * * *}", zone = "Asia/Kolkata")
	public int deleteExpiredKeys() {
		int deleted = keys.deleteExpired(Instant.now());
		log.info("Deleted {} expired idempotency keys", deleted);
		return deleted;
	}

}
