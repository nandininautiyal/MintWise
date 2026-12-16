package com.mintwise.money.config;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mintwise.money.transactions.domain.CategorySource;
import com.mintwise.money.transactions.domain.Direction;
import com.mintwise.money.transactions.domain.NewTransaction;

/**
 * Made-up but realistic transactions of a young salaried person in an Indian city, for trying
 * the API by hand. Synthetic only: no real person's data, no account numbers.
 * <p>
 * A plain class with no Spring in it: give it a date range and a {@link Random}, get a list.
 * The same seed always gives the same list, which makes it easy to test.
 */
final class SyntheticTransactions {

	private SyntheticTransactions() {
	}

	/** Transactions for every day from {@code from} to {@code to}, both inclusive, oldest first. */
	static List<NewTransaction> generate(LocalDate from, LocalDate to, Random random) {
		List<NewTransaction> out = new ArrayList<>();
		for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
			addMonthlyItems(out, day, random);
			addEverydayItems(out, day, random);
		}
		return out;
	}

	/** Things that happen on a fixed day each month. */
	private static void addMonthlyItems(List<NewTransaction> out, LocalDate day, Random random) {
		switch (day.getDayOfMonth()) {
			case 1 -> out.add(credit(day, 85_000_00, "NEFT SALARY ACME TECHNOLOGIES PVT LTD", "Acme Technologies",
					"SALARY", CategorySource.RULE));
			// Rent paid by UPI to a person: no merchant, which the API must handle.
			case 3 -> out.add(debit(day, 22_000_00, "UPI RENT TRANSFER", null, "RENT", CategorySource.RULE));
			// A monthly SIP. Only the product category; never a named scheme.
			case 5 -> out.add(debit(day, 5_000_00, "ACH SIP MUTUAL FUND", "Mutual fund SIP", "INVESTMENTS",
					CategorySource.RULE));
			case 7 -> out.add(debit(day, 649_00, "NETFLIX SUBSCRIPTION", "Netflix", "SUBSCRIPTIONS",
					CategorySource.DICTIONARY));
			case 10 -> out.add(debit(day, rupees(random, 1_100, 2_400), "BESCOM ELECTRICITY BILL", "BESCOM",
					"BILLS_UTILITIES", CategorySource.DICTIONARY));
			case 12 -> out.add(debit(day, 119_00, "SPOTIFY PREMIUM", "Spotify", "SUBSCRIPTIONS",
					CategorySource.DICTIONARY));
			case 15 -> out.add(debit(day, 349_00, "JIO PREPAID RECHARGE", "Jio", "BILLS_UTILITIES",
					CategorySource.DICTIONARY));
			case 18 -> out.add(debit(day, 1_500_00, "UPI TRANSFER TO FRIEND", null, "TRANSFERS", CategorySource.RULE));
			case 22 -> out.add(debit(day, 1_250_00, "TERM INSURANCE PREMIUM", "Term insurance", "INSURANCE",
					CategorySource.RULE));
			default -> {
				// nothing on other days
			}
		}
	}

	/** Things that happen on some days, by chance. */
	private static void addEverydayItems(List<NewTransaction> out, LocalDate day, Random random) {
		boolean weekend = day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY;

		if (random.nextDouble() < 0.35) {
			boolean swiggy = random.nextBoolean();
			out.add(debit(day, rupees(random, 180, 750), swiggy ? "UPI SWIGGY" : "UPI ZOMATO",
					swiggy ? "Swiggy" : "Zomato", "FOOD_DELIVERY", CategorySource.DICTIONARY));
		}
		if (!weekend && random.nextDouble() < 0.30) {
			boolean uber = random.nextBoolean();
			out.add(debit(day, rupees(random, 120, 450), uber ? "UPI UBER INDIA" : "UPI OLA CABS",
					uber ? "Uber" : "Ola", "TRANSPORT", CategorySource.DICTIONARY));
		}
		if (day.getDayOfWeek() == DayOfWeek.SATURDAY) {
			out.add(debit(day, rupees(random, 900, 2_500), "BIGBASKET ORDER", "BigBasket", "GROCERIES",
					CategorySource.DICTIONARY));
		}
		if (random.nextDouble() < 0.15) {
			out.add(debit(day, rupees(random, 150, 600), "UPI BLINKIT", "Blinkit", "GROCERIES",
					CategorySource.DICTIONARY));
		}
		if (weekend && random.nextDouble() < 0.40) {
			out.add(debit(day, rupees(random, 400, 1_800), "POS CAFE AND RESTAURANT", "Corner Cafe", "DINING_OUT",
					CategorySource.RULE));
		}
		if (random.nextDouble() < 0.06) {
			out.add(debit(day, rupees(random, 499, 3_999), "AMAZON PAY INDIA", "Amazon", "SHOPPING",
					CategorySource.DICTIONARY));
		}
		if (random.nextDouble() < 0.04) {
			out.add(debit(day, rupees(random, 300, 800), "BOOKMYSHOW TICKETS", "BookMyShow", "ENTERTAINMENT",
					CategorySource.DICTIONARY));
		}
		if (random.nextDouble() < 0.03) {
			out.add(debit(day, rupees(random, 200, 900), "APOLLO PHARMACY", "Apollo Pharmacy", "HEALTH",
					CategorySource.DICTIONARY));
		}
	}

	/** A random whole-rupee amount between min and max rupees, returned in paise. */
	private static long rupees(Random random, int min, int max) {
		return (min + random.nextInt(max - min + 1)) * 100L;
	}

	private static NewTransaction debit(LocalDate day, long paise, String description, String merchant,
			String category, CategorySource source) {
		return new NewTransaction(day, paise, Direction.DEBIT, description, merchant, category, source);
	}

	private static NewTransaction credit(LocalDate day, long paise, String description, String merchant,
			String category, CategorySource source) {
		return new NewTransaction(day, paise, Direction.CREDIT, description, merchant, category, source);
	}

}
