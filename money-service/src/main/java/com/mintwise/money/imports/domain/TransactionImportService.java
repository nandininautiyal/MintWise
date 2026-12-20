package com.mintwise.money.imports.domain;

import java.util.Optional;
import java.util.UUID;

import com.mintwise.money.transactions.domain.TransactionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The internal import of one statement batch, idempotent by key (LLD Section 5).
 * <p>
 * Everything happens in one database transaction ({@code @Transactional} on
 * {@link #importBatch}): the lock, the check for a stored response, the inserted rows and the
 * stored response. A crash or error anywhere rolls all of it back, so a retry always starts
 * clean, and rows are never saved without the response that describes them (or the reverse).
 */
@Service
public class TransactionImportService {

	/** At most this many rows per batch; more is 413. */
	public static final int MAX_BATCH_SIZE = 500;

	private static final Logger log = LoggerFactory.getLogger(TransactionImportService.class);

	private final IdempotencyService idempotency;

	private final TransactionService transactionService;

	public TransactionImportService(IdempotencyService idempotency, TransactionService transactionService) {
		this.idempotency = idempotency;
		this.transactionService = transactionService;
	}

	/**
	 * Imports the batch once, however many times it arrives with the same key.
	 * <ol>
	 * <li>Too many rows: 413, before any database work.</li>
	 * <li>Hash the request.</li>
	 * <li>Take the advisory lock for (user, key); another copy running now means 409.</li>
	 * <li>A stored response for the key: return it if the request hash matches (a retry), else
	 * 422 (the key was reused for a different request).</li>
	 * <li>Insert the rows, skipping ones the user already has, and count what was inserted.</li>
	 * <li>Store the response under the key. Commit releases the lock.</li>
	 * </ol>
	 */
	@Transactional
	public ImportResult importBatch(UUID userId, String idempotencyKey, ImportBatch batch) {
		int received = batch.transactions().size();
		if (received > MAX_BATCH_SIZE) {
			throw new BatchTooLargeException(received, MAX_BATCH_SIZE);
		}
		String requestHash = idempotency.requestHash(batch);
		idempotency.lock(userId, idempotencyKey);

		Optional<ImportResult> stored =
				idempotency.findStoredResponse(userId, idempotencyKey, requestHash, ImportResult.class);
		if (stored.isPresent()) {
			log.info("Import replayed from idempotency key: userId={}", userId);
			return stored.get();
		}

		int inserted = transactionService.importAll(userId, batch.statementId(), batch.transactions());
		ImportResult result = new ImportResult(received, inserted, received - inserted);
		idempotency.store(userId, idempotencyKey, requestHash, 200, result);
		// Counts and ids only: never descriptions or amounts in logs.
		log.info("Import done: userId={} received={} inserted={}", userId, received, inserted);
		return result;
	}

}
