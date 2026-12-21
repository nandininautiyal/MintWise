package com.mintwise.money.goals.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Table-driven tests of the goal plan arithmetic. Amounts in paise (100 paise = Rs 1), rates in
 * basis points (1200 = 12.00% a year = 1.00% a month). Each row has its hand calculation in rupees.
 * <pre>
 *   P = (FV - PV(1+r)^n) * r / ((1+r)^n - 1),    r = 0:  P = (FV - PV) / n
 *   inflation (n > 12 only): FV x (1+i)^fullYears x (1 + i x extraMonths/12)
 *   P rounded UP to the next whole rupee
 * </pre>
 */
class GoalPlanCalculatorTest {

	private final GoalPlanCalculator calculator = new GoalPlanCalculator();

	@ParameterizedTest(name = "[{index}] target {0}, saved {1}, {2} months, return {3}, inflation {4} -> {5}/month")
	@CsvSource(textBlock = """
			# target,   saved,   months, return, inflation, monthly, adjusted target
			# 1. r = 0, divides exactly: 12,000 / 12 = Rs 1,000
			  1200000,  0,       12,     0,      0,         100000,  1200000
			# 2. r = 0, round-up: 10,000 / 3 = 3,333.33 -> Rs 3,334
			  1000000,  0,       3,      0,      0,         333400,  1000000
			# 3. round-up of a single paisa: Rs 1,000.01 in 1 month -> Rs 1,001
			  100001,   0,       1,      0,      0,         100100,  100001
			# 4. 1 month away: when n = 1 the formula is FV - PV(1+r) = 5,000 - 1,000 x 1.01 = Rs 3,990
			  500000,   100000,  1,      1200,   0,         399000,  500000
			# 5. with return: 12,000 x 0.01 / (1.01^12 - 1) = 120 / 0.126825 = 946.19 -> Rs 947
			  1200000,  0,       12,     1200,   0,         94700,   1200000
			# 6. already on track: saved = target, nothing left to save
			  1000000,  1000000, 12,     1200,   600,       0,       1000000
			# 7. on track through growth: 9,500 x 1.01^6 = 10,084.44 >= 10,000
			  1000000,  950000,  6,      1200,   0,         0,       1000000
			# 8. inflation OFF at exactly 12 months (6% ignored): 12,000 / 12 = Rs 1,000
			  1200000,  0,       12,     0,      600,       100000,  1200000
			# 9. inflation ON at 13 months: 12,000 x 1.06 x (1 + 0.06 x 1/12) = 12,000 x 1.0653
			#    = 12,783.60; / 13 = 983.35 -> Rs 984
			  1200000,  0,       13,     0,      600,       98400,   1278360
			# 10. inflation ON, 2 full years: 1,00,000 x 1.06^2 = 1,12,360; / 24 = 4,681.67 -> Rs 4,682
			  10000000, 0,       24,     0,      600,       468200,  11236000
			# 11. inflation and return together: FV = 1,12,360; saved 20,000 x 1.01^24 = 25,394.69;
			#     (1,12,360 - 25,394.69) x 0.01 / (1.01^24 - 1) = 869.65 / 0.269735 = 3,224.11 -> Rs 3,225
			  10000000, 2000000, 24,     1200,   600,       322500,  11236000
			""")
	void monthlyAmount(long target, long saved, int months, int returnBps, int inflationBps, long expectedMonthly,
			long expectedAdjustedTarget) {
		GoalPlan plan = calculator.plan(new GoalPlanInput(target, saved, months, returnBps, inflationBps));

		assertThat(plan.monthlyPaise()).isEqualTo(expectedMonthly);
		assertThat(plan.inflationAdjustedTargetPaise()).isEqualTo(expectedAdjustedTarget);
		assertThat(plan.months()).isEqualTo(months);
		assertThat(plan.onTrack()).isEqualTo(expectedMonthly == 0);
		assertThat(plan.monthlyPaise() % 100).as("whole rupees").isZero();
	}

	@Test
	void assumptionsExplainTheRateConversionAndInflation() {
		GoalPlan plan = calculator.plan(new GoalPlanInput(1200000, 0, 24, 1200, 600));

		assertThat(plan.assumptions()).contains("Assumed return 12.00% a year, compounded monthly (1.00% a month)",
				"Monthly amount rounded up to the next whole rupee");
		assertThat(plan.assumptions()).anyMatch(text -> text.startsWith("Target raised for inflation of 6.00% a year"));
	}

	@Test
	void monthlyRateThatIsNotExactSaysAbout() {
		// 650 bps / 12 = 0.541666...% a month
		GoalPlan plan = calculator.plan(new GoalPlanInput(1200000, 0, 6, 650, 0));

		assertThat(plan.assumptions()).contains("Assumed return 6.50% a year, compounded monthly (about 0.54% a month)",
				"No inflation adjustment, because the goal is 12 months away or less");
	}

	@Test
	void rejectsImpossibleInput() {
		assertThatThrownBy(() -> new GoalPlanInput(100000, 0, 0, 1200, 600))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("months");
		assertThatThrownBy(() -> new GoalPlanInput(0, 0, 12, 1200, 600)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new GoalPlanInput(100000, -1, 12, 1200, 600))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new GoalPlanInput(100000, 0, 12, -1, 600)).isInstanceOf(IllegalArgumentException.class);
	}

}
