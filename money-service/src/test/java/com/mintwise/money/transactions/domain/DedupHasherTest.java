package com.mintwise.money.transactions.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DedupHasherTest {

	private static final UUID USER = UUID.fromString("00000000-0000-0000-0000-000000000001");

	private static final UUID OTHER_USER = UUID.fromString("00000000-0000-0000-0000-000000000002");

	private static final LocalDate NOV_28 = LocalDate.of(2026, 11, 28);

	@Test
	void matchesAHashWorkedOutByHand() {
		// Computed outside Java:
		// printf '%s' '00000000-0000-0000-0000-000000000001|2026-11-28|48900|DEBIT|UPI SWIGGY|1' | sha256sum
		assertThat(DedupHasher.hashes(USER, List.of(row(48900, Direction.DEBIT, "UPI SWIGGY"))))
			.containsExactly("629493200874180369dd9b532579f7ea0649bcacf7ebe093fff7ede391fe2a08");
	}

	@ParameterizedTest
	@CsvSource({
			"UPI SWIGGY,          UPI SWIGGY",
			"'  UPI SWIGGY  ',    UPI SWIGGY",
			"'upi   swiggy',      UPI SWIGGY",
			"'UPI\tSWIGGY',       UPI SWIGGY" })
	void normalisesSpacingAndCase(String description, String expected) {
		assertThat(DedupHasher.normalise(description)).isEqualTo(expected);
	}

	@Test
	void descriptionsThatNormaliseTheSameHashTheSame() {
		String a = DedupHasher.hashes(USER, List.of(row(48900, Direction.DEBIT, "UPI SWIGGY"))).getFirst();
		String b = DedupHasher.hashes(USER, List.of(row(48900, Direction.DEBIT, " upi  swiggy "))).getFirst();
		assertThat(a).isEqualTo(b);
	}

	/** Each field in the hash changes it; a row that differs in any one is a different transaction. */
	@Test
	void everyHashedFieldMatters() {
		NewTransaction base = row(48900, Direction.DEBIT, "UPI SWIGGY");
		String baseHash = DedupHasher.hashes(USER, List.of(base)).getFirst();

		List<String> variants = List.of(
				DedupHasher.hashes(OTHER_USER, List.of(base)).getFirst(),
				DedupHasher.hashes(USER, List.of(new NewTransaction(NOV_28.plusDays(1), 48900, Direction.DEBIT,
						"UPI SWIGGY", "Swiggy", "FOOD_DELIVERY", CategorySource.DICTIONARY))).getFirst(),
				DedupHasher.hashes(USER, List.of(row(48901, Direction.DEBIT, "UPI SWIGGY"))).getFirst(),
				DedupHasher.hashes(USER, List.of(row(48900, Direction.CREDIT, "UPI SWIGGY"))).getFirst(),
				DedupHasher.hashes(USER, List.of(row(48900, Direction.DEBIT, "UPI ZOMATO"))).getFirst());

		assertThat(variants).doesNotContain(baseHash).doesNotHaveDuplicates();
	}

	/** Merchant and category come from the categoriser and may change; the transaction does not. */
	@Test
	void merchantAndCategoryAreNotHashed() {
		NewTransaction a = new NewTransaction(NOV_28, 48900, Direction.DEBIT, "UPI SWIGGY", "Swiggy", "FOOD_DELIVERY",
				CategorySource.DICTIONARY);
		NewTransaction b = new NewTransaction(NOV_28, 48900, Direction.DEBIT, "UPI SWIGGY", null, "OTHER",
				CategorySource.DEFAULT);
		assertThat(DedupHasher.hashes(USER, List.of(a))).isEqualTo(DedupHasher.hashes(USER, List.of(b)));
	}

	/** Two Rs 40 chais on one day, and a third: three distinct hashes, numbered in order. */
	@Test
	void identicalRowsInOneBatchGetOccurrenceNumbers() {
		NewTransaction chai = row(4000, Direction.DEBIT, "UPI CHAI POINT");
		NewTransaction other = row(48900, Direction.DEBIT, "UPI SWIGGY");

		List<String> hashes = DedupHasher.hashes(USER, List.of(chai, other, chai, chai));

		assertThat(hashes).hasSize(4).doesNotHaveDuplicates();
		String prefix = USER + "|2026-11-28|4000|DEBIT|UPI CHAI POINT|";
		assertThat(hashes.get(0)).isEqualTo(DedupHasher.sha256Hex(prefix + 1));
		assertThat(hashes.get(2)).isEqualTo(DedupHasher.sha256Hex(prefix + 2));
		assertThat(hashes.get(3)).isEqualTo(DedupHasher.sha256Hex(prefix + 3));
	}

	/**
	 * Occurrences restart for every call: the same row in two batches gets the same hash, so the
	 * second copy is recognised as a duplicate (overlapping statements).
	 */
	@Test
	void sameRowInTwoBatchesHashesTheSame() {
		NewTransaction chai = row(4000, Direction.DEBIT, "UPI CHAI POINT");
		assertThat(DedupHasher.hashes(USER, List.of(chai, chai)))
			.isEqualTo(DedupHasher.hashes(USER, List.of(chai, chai)));
	}

	private static NewTransaction row(long amountPaise, Direction direction, String description) {
		return new NewTransaction(NOV_28, amountPaise, direction, description, "Swiggy", "FOOD_DELIVERY",
				CategorySource.DICTIONARY);
	}

}
