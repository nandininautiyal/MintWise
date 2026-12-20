package com.mintwise.money.transactions.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import com.mintwise.common.error.NotFoundException;
import com.mintwise.common.error.ValidationFailedException;
import com.mintwise.common.error.VersionConflictException;
import com.mintwise.money.transactions.infra.CategoryRepository;
import com.mintwise.money.transactions.infra.CategoryTotalsQuery;
import com.mintwise.money.transactions.infra.MerchantOverrideRepository;
import com.mintwise.money.transactions.infra.TransactionBulkWriter;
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

	private final TransactionBulkWriter bulkWriter;

	private final CategoryTotalsQuery categoryTotalsQuery;

	public TransactionService(TransactionRepository transactions, TransactionListQuery listQuery,
			CategoryRepository categories, MerchantOverrideRepository merchantOverrides,
			TransactionBulkWriter bulkWriter, CategoryTotalsQuery categoryTotalsQuery) {
		this.transactions = transactions;
		this.listQuery = listQuery;
		this.categories = categories;
		this.merchantOverrides = merchantOverrides;
		this.bulkWriter = bulkWriter;
		this.categoryTotalsQuery = categoryTotalsQuery;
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

	/**
	 * The user's net total per category for {@code month}, and for the previous months (up to 3)
	 * that the user's history fully covers. Used by the spending summary.
	 * <p>
	 * Two small queries: the earliest transaction date decides which previous months count
	 * ({@link CategoryTotals#fullyCoveredPreviousMonths}), then one GROUP BY query sums exactly
	 * those months, so a partly covered month adds neither to the sum nor to the divisor.
	 */
	@Transactional(readOnly = true)
	public CategoryTotals categoryTotals(UUID userId, YearMonth month) {
		LocalDate earliest = categoryTotalsQuery.earliestTransactionDate(userId).orElse(null);
		int coveredMonths = CategoryTotals.fullyCoveredPreviousMonths(earliest, month);
		return new CategoryTotals(categoryTotalsQuery.forMonth(userId, month, coveredMonths), coveredMonths);
	}

	/** True if the user has at least one transaction. */
	@Transactional(readOnly = true)
	public boolean hasAny(UUID userId) {
		return transactions.existsByUserId(userId);
	}

	/**
	 * Saves new transactions for the user, skipping any the user already has (same dedup hash, see
	 * {@link DedupHasher}). The write path for both the internal import and the dev seed.
	 * <p>
	 * Every category is checked first, so an unknown code is a clean 400 and nothing is written.
	 * Runs inside the caller's transaction if there is one (the import's), so its rows commit or
	 * roll back together with the caller's other work.
	 * @param statementId the statement the rows came from; null for dev seed data
	 * @return how many rows were actually inserted (the rest were duplicates)
	 */
	@Transactional
	public int importAll(UUID userId, UUID statementId, List<NewTransaction> newTransactions) {
		Set<String> codes = new HashSet<>();
		newTransactions.forEach(t -> codes.add(t.categoryCode()));
		codes.forEach(this::requireKnownCategory);

		List<String> hashes = DedupHasher.hashes(userId, newTransactions);
		return bulkWriter.insertIgnoringDuplicates(userId, statementId, newTransactions, hashes, Instant.now());
	}

	/** The user's "this merchant is always this category" rules, ordered by merchant key. */
	@Transactional(readOnly = true)
	public List<MerchantOverrideView> merchantOverrides(UUID userId) {
		return merchantOverrides.findAllByUserId(userId);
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

}
