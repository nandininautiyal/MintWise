package com.mintwise.money.transactions.domain;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

import com.mintwise.common.error.ValidationFailedException;

/**
 * Where a page of the transaction list ended: the date and id of its last row. The next page
 * starts just after this row in (txn_date DESC, id DESC) order.
 * <p>
 * Clients see it only as an opaque string: {@code "2026-11-28|0b7f...-..."} in URL-safe Base64
 * without padding, so it can go into a query string unescaped. They must send it back unchanged;
 * we are free to change what is inside later. It is not a secret: anyone can decode it, and it
 * only ever narrows a query that is already limited to the caller's own rows.
 */
public record PageCursor(LocalDate date, UUID id) {

	private static final String SEPARATOR = "|";

	private static final String INVALID = "cursor is not valid; use the nextCursor from the previous page";

	public String encode() {
		String plain = date + SEPARATOR + id;
		return Base64.getUrlEncoder().withoutPadding().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * Reads a cursor that {@link #encode()} produced.
	 * @throws ValidationFailedException (400) for anything else, so a tampered cursor is the
	 * client's error, not a 500
	 */
	public static PageCursor decode(String cursor) {
		try {
			String plain = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
			int separator = plain.indexOf(SEPARATOR);
			if (separator < 0) {
				throw new ValidationFailedException(INVALID);
			}
			LocalDate date = LocalDate.parse(plain.substring(0, separator));
			UUID id = UUID.fromString(plain.substring(separator + 1));
			return new PageCursor(date, id);
		}
		catch (IllegalArgumentException | DateTimeParseException ex) {
			// Bad Base64, bad date or bad UUID. (UUID.fromString and Base64 throw
			// IllegalArgumentException; LocalDate.parse throws DateTimeParseException.)
			throw new ValidationFailedException(INVALID);
		}
	}

}
