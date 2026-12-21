package com.mintwise.money.goals.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * How much to save each month to reach a goal. Plain Java (no Spring, no database), so every
 * number can be checked by hand in a unit test. See docs/lld-money.md, Section 6.
 * <p>
 * The monthly amount P solves "what I have saved, plus P every month, both growing at r a month,
 * reaches the target after n months":
 * <pre>
 *     P = (FV - PV(1+r)^n) * r / ((1+r)^n - 1)
 * </pre>
 * with FV = target, PV = saved, n = months, r = annual return / 12.
 * <ul>
 * <li>r = 0 would divide 0 by 0, so then P = (FV - PV) / n: no growth, split what is left evenly.</li>
 * <li>If savings alone already reach FV, P = 0 (on track).</li>
 * <li>Goals more than 12 months away: FV is first raised for inflation, compounding each full
 * year and adding simple interest for the months left over:
 * {@code FV x (1+i)^fullYears x (1 + i x extraMonths/12)}.</li>
 * <li>P is rounded UP to the next whole rupee, so following the plan never falls short. The
 * inflated target is rounded up to the next paisa for the same reason.</li>
 * </ul>
 * All arithmetic uses {@link BigDecimal} with {@link MathContext#DECIMAL64} (16 significant
 * digits), never double, so results are exact decimals and the same on every machine.
 */
public final class GoalPlanCalculator {

	/** Goals this many months away or fewer are not adjusted for inflation. */
	static final int INFLATION_THRESHOLD_MONTHS = 12;

	private static final MathContext MC = MathContext.DECIMAL64;

	private static final BigDecimal BPS_PER_UNIT = BigDecimal.valueOf(10_000);

	private static final BigDecimal TWELVE = BigDecimal.valueOf(12);

	private static final BigDecimal PAISE_PER_RUPEE = BigDecimal.valueOf(100);

	public GoalPlan plan(GoalPlanInput input) {
		int months = input.months();
		List<String> assumptions = new ArrayList<>();
		assumptions.add(returnAssumption(input.annualReturnBps()));

		long targetPaise = input.targetPaise();
		if (months > INFLATION_THRESHOLD_MONTHS) {
			targetPaise = inflate(targetPaise, months, input.annualInflationBps());
			assumptions.add("Target raised for inflation of " + percent(input.annualInflationBps())
					+ " a year, because the goal is more than 12 months away (compounded each full year, "
					+ "simple interest for the remaining months)");
		}
		else {
			assumptions.add("No inflation adjustment, because the goal is 12 months away or less");
		}
		assumptions.add("You put the money aside at the end of each month");
		assumptions.add("Monthly amount rounded up to the next whole rupee");

		BigDecimal monthly = monthlyPaise(BigDecimal.valueOf(targetPaise), BigDecimal.valueOf(input.savedPaise()),
				months, monthlyRate(input.annualReturnBps()));
		return new GoalPlan(roundUpToRupee(monthly), targetPaise, months, assumptions);
	}

	/** The unrounded monthly amount in paise; zero (never negative) when already on track. */
	private static BigDecimal monthlyPaise(BigDecimal fv, BigDecimal pv, int n, BigDecimal r) {
		if (r.signum() == 0) {
			BigDecimal stillNeeded = fv.subtract(pv);
			if (stillNeeded.signum() <= 0) {
				return BigDecimal.ZERO;
			}
			return stillNeeded.divide(BigDecimal.valueOf(n), MC);
		}
		BigDecimal growth = BigDecimal.ONE.add(r).pow(n, MC); // (1+r)^n
		BigDecimal stillNeeded = fv.subtract(pv.multiply(growth, MC)); // FV - PV(1+r)^n
		if (stillNeeded.signum() <= 0) {
			return BigDecimal.ZERO;
		}
		return stillNeeded.multiply(r, MC).divide(growth.subtract(BigDecimal.ONE), MC);
	}

	/** FV x (1+i)^fullYears x (1 + i x extraMonths/12), rounded up to the next paisa. */
	private static long inflate(long targetPaise, int months, int inflationBps) {
		BigDecimal i = BigDecimal.valueOf(inflationBps).divide(BPS_PER_UNIT, MC);
		int fullYears = months / 12;
		int extraMonths = months % 12;
		BigDecimal compounded = BigDecimal.ONE.add(i).pow(fullYears, MC);
		BigDecimal partYear =
				BigDecimal.ONE.add(i.multiply(BigDecimal.valueOf(extraMonths)).divide(TWELVE, MC));
		BigDecimal inflated = BigDecimal.valueOf(targetPaise).multiply(compounded, MC).multiply(partYear, MC);
		return inflated.setScale(0, RoundingMode.CEILING).longValueExact();
	}

	/** Annual basis points to a monthly rate: 1200 bps = 0.12 a year = 0.01 a month. */
	private static BigDecimal monthlyRate(int annualBps) {
		return BigDecimal.valueOf(annualBps).divide(BPS_PER_UNIT, MC).divide(TWELVE, MC);
	}

	/** Paise up to the next whole rupee: 94,618.55 paise -> 94,700 paise (Rs 947). */
	private static long roundUpToRupee(BigDecimal paise) {
		return paise.divide(PAISE_PER_RUPEE, MC)
			.setScale(0, RoundingMode.CEILING)
			.multiply(PAISE_PER_RUPEE)
			.longValueExact();
	}

	/** "Assumed return 12.00% a year, compounded monthly (1.00% a month)". */
	private static String returnAssumption(int annualBps) {
		BigDecimal monthlyPercent = BigDecimal.valueOf(annualBps).divide(BigDecimal.valueOf(1200), MC);
		BigDecimal shown = monthlyPercent.setScale(2, RoundingMode.HALF_UP);
		String approx = (shown.compareTo(monthlyPercent) == 0) ? "" : "about ";
		return "Assumed return " + percent(annualBps) + " a year, compounded monthly (" + approx + shown
				+ "% a month)";
	}

	/** 650 bps -> "6.50%". */
	private static String percent(int bps) {
		return BigDecimal.valueOf(bps, 2) + "%";
	}

}
