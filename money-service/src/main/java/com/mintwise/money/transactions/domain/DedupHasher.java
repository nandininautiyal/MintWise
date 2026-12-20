package com.mintwise.money.transactions.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Computes {@code transactions.dedup_hash}: the fingerprint that lets the database recognise the
 * same transaction arriving twice, for example from two statements with overlapping dates.
 * <p>
 * hash = SHA-256 (hex) of {@code userId|date|amountPaise|direction|normalisedDescription|occurrence}.
 * <ul>
 * <li><b>Normalised description</b>: trimmed, runs of whitespace collapsed to one space, upper-case.
 * Banks are not consistent about spacing and case; "upi  swiggy" and "UPI SWIGGY" are the same row.</li>
 * <li><b>Occurrence</b>: 1, 2, 3... for rows that are identical (after normalising) within one call.
 * Two genuinely equal purchases on one day (two Rs 40 chais) would otherwise get the same hash and
 * the second would be dropped as a duplicate. ingestion-service already makes repeats distinct
 * across the whole statement before sending (LLD Section 5); this per-batch count is a safety net.</li>
 * </ul>
 * Merchant and category are left out on purpose: they come from our categoriser and can change,
 * but the transaction they describe stays the same.
 * <p>
 * Plain Java with no Spring in it, so it is trivial to unit-test.
 */
public final class DedupHasher {

	private static final String SEPARATOR = "|";

	private DedupHasher() {
	}

	/**
	 * One hash per row, in the same order as {@code rows}. Order matters only for identical rows:
	 * the first gets occurrence 1, the next 2, and so on.
	 */
	public static List<String> hashes(UUID userId, List<NewTransaction> rows) {
		// How many times we have seen each identical row so far in this list.
		Map<String, Integer> seen = new HashMap<>();
		List<String> out = new ArrayList<>(rows.size());
		for (NewTransaction row : rows) {
			String fields = userId + SEPARATOR + row.date() + SEPARATOR + row.amountPaise() + SEPARATOR
					+ row.direction() + SEPARATOR + normalise(row.description());
			int occurrence = seen.merge(fields, 1, Integer::sum);
			out.add(sha256Hex(fields + SEPARATOR + occurrence));
		}
		return out;
	}

	/** Trimmed, single-spaced, upper-case. {@code \s+} matches any run of spaces, tabs or newlines. */
	static String normalise(String description) {
		return description.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
	}

	/** SHA-256 in lower-case hex: 64 characters, the size of the CHAR(64) column. */
	static String sha256Hex(String text) {
		try {
			MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(sha256.digest(text.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			// Every Java runtime must provide SHA-256, so this cannot happen.
			throw new IllegalStateException(ex);
		}
	}

}
