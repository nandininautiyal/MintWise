package com.mintwise.money.transactions.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mintwise.common.error.NotFoundException;
import com.mintwise.common.error.ValidationFailedException;
import com.mintwise.common.error.VersionConflictException;
import com.mintwise.money.transactions.infra.CategoryRepository;
import com.mintwise.money.transactions.infra.MerchantOverrideRepository;
import com.mintwise.money.transactions.infra.TransactionListQuery;
import com.mintwise.money.transactions.infra.TransactionRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactions and the user's category corrections. The public entry point of the transactions
 * feature: other features use this, never the repositories or the {@link Transaction} entity.
 * <p>
 * Every method takes the user id from the caller ({@code CurrentUser.id()} in the controller) and
 * scopes every query by it.
 */
@Service
public class TransactionService {

	private static final String CONFLICT_DETAIL =
			"The transaction was changed by another request. Reload it and try again.";

	private final TransactionRepository transactions;

	private final TransactionListQuery listQuery;

	private final CategoryRepository categories;

	private final MerchantOverrideRepository merchantOverrides;

	public TransactionService(TransactionRepository transactions, TransactionListQuery listQuery,
			CategoryRepository categories, MerchantOverrideRepository merchantOverrides) {
		this.transactions = transactions;
		this.listQuery = listQuery;
		this.categories = categories;
		this.merchantOverrides = merchantOverrides;
	}

	/**
	 * One page of the user's transactions, newest first.
	 * <p>
	 * We ask the database for one row more than {@code limit}. If it comes back, there is a next
	 * page, and its cursor points at the last row we return (not the extra one). This avoids a
	 * separate COUNT query.
	 * @param cursor the previous page's nextCursor, or null for the first page
	 */
	@Transactional(readOnly = true)
	public TransactionPage list(UUID userId, TransactionFilter filter, String cursor, int limit) {
		if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
			throw new ValidationFailedException("from must be on or before to");
		}
		if (filter.categoryCode() != null) {
			requireKnownCategory(filter.categoryCode());
		}
		PageCursor after = (cursor == null) ? null : PageCursor.decode(cursor);

		List<TransactionView> rows = listQuery.find(userId, filter, after, limit + 1);
		if (rows.size() <= limit) {
			return new TransactionPage(rows, null);
		}
		List<TransactionView> page = rows.subList(0, limit);
		TransactionView last = page.get(limit - 1);
		return new TransactionPage(List.copyOf(page), new PageCursor(last.date(), last.id()).encode());
	}

	/**
	 * Sets the category the user chose, and optionally remembers it for the merchant.
	 * Checks run in this order:
	 * <ol>
	 * <li>The transaction must be the caller's, else 404 (the same answer as "doesn't exist", so
	 * ids can't be probed).</li>
	 * <li>The category must exist, else 400. Checked before writing, so the database's foreign
	 * key never has to reject it.</li>
	 * <li>The client must have edited the stored version, else 409. As in UserService, a save that
	 * slips in between our read and our write is caught by Hibernate's version check on flush.</li>
	 * </ol>
	 * The transaction update and the merchant rule are in one database transaction: both are
	 * saved, or neither is.
	 */
	@Transactional
	public TransactionView recategorise(UUID userId, UUID transactionId, CategoryChange change) {
		Transaction txn = transactions.findByIdAndUserId(transactionId, userId)
			.orElseThrow(() -> new NotFoundException("Transaction not found"));
		requireKnownCategory(change.categoryCode());
		if (txn.getVersion() != change.expectedVersion()) {
			throw new VersionConflictException(CONFLICT_DETAIL);
		}
		String merchantKey = merchantKey(txn.getMerchant());
		if (change.rememberForMerchant() && merchantKey == null) {
			throw new ValidationFailedException(
					"rememberForMerchant needs a transaction with a merchant; this one has none");
		}

		txn.recategorise(change.categoryCode());
		try {
			// Write the UPDATE now, so a version clash surfaces here and the result has the new version.
			transactions.flush();
		}
		catch (OptimisticLockingFailureException ex) {
			throw new VersionConflictException(CONFLICT_DETAIL);
		}
		if (change.rememberForMerchant()) {
			merchantOverrides.upsert(userId, merchantKey, change.categoryCode(), Instant.now());
		}
		return TransactionView.from(txn);
	}

	/** True if the user has at least one transaction. */
	@Transactional(readOnly = true)
	public boolean hasAny(UUID userId) {
		return transactions.existsByUserId(userId);
	}

	/**
	 * Saves new transactions for the user. Used by the dev seed endpoint; the real import
	 * (task 5) will write in bulk with its own duplicate handling.
	 * @return how many were saved
	 */
	@Transactional
	public int addAll(UUID userId, List<NewTransaction> newTransactions) {
		Set<String> codes = new HashSet<>();
		newTransactions.forEach(t -> codes.add(t.categoryCode()));
		codes.forEach(this::requireKnownCategory);

		Instant now = Instant.now();
		// How many identical rows we have already seen in this batch; see dedupHash.
		Map<String, Integer> seen = new HashMap<>();
		List<Transaction> entities = newTransactions.stream().map(data -> {
			String fields = data.date() + "|" + data.amountPaise() + "|" + data.direction() + "|"
					+ data.description();
			int occurrence = seen.merge(fields, 1, Integer::sum);
			return new Transaction(UUID.randomUUID(), userId, data, dedupHash(fields, occurrence), now);
		}).toList();
		transactions.saveAll(entities);
		return entities.size();
	}

	/**
	 * Merchant names as rule keys: trimmed and lower-case, so "Swiggy " and "SWIGGY" share a rule.
	 * Null for a missing or blank merchant.
	 */
	static String merchantKey(String merchant) {
		if (merchant == null || merchant.isBlank()) {
			return null;
		}
		return merchant.trim().toLowerCase(Locale.ROOT);
	}

	private void requireKnownCategory(String code) {
		if (!categories.existsById(code)) {
			throw new ValidationFailedException("Unknown category: " + code);
		}
	}

	/**
	 * A temporary SHA-256 over the transaction's fields, in hex (64 characters, the size of the
	 * column). The occurrence number keeps two genuinely identical rows apart, such as two equal
	 * coffees on the same day. Task 5 replaces this with the real DedupHasher.
	 */
	private static String dedupHash(String fields, int occurrence) {
		try {
			MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
			byte[] hash = sha256.digest((fields + "#" + occurrence).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		}
		catch (NoSuchAlgorithmException ex) {
			// Every Java runtime must provide SHA-256, so this cannot happen.
			throw new IllegalStateException(ex);
		}
	}

}
