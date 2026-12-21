package com.mintwise.money.goals.domain;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Default rates for goal plans, read from {@code mintwise.goals.*} in application.properties.
 * <p>
 * {@code @ConfigurationProperties}: Spring Boot copies the matching properties into this record
 * at startup ({@code return-bps.one-to-five-years} becomes {@code returnBps.oneToFiveYears}).
 * {@code @Validated}: the app refuses to start if a value is missing or out of range, instead of
 * failing on the first plan request.
 *
 * @param inflationBps assumed inflation a year, in basis points
 * @param returnBps default assumed return a year for each horizon, in basis points
 * @param source where the values come from, shown to the user next to every default
 */
@Validated
@ConfigurationProperties("mintwise.goals")
public record GoalAssumptions(
		@NotNull @Min(0) @Max(3000) Integer inflationBps,
		@NotNull @Valid ReturnBps returnBps,
		@NotBlank String source) {

	public record ReturnBps(
			@NotNull @Min(0) @Max(3000) Integer underOneYear,
			@NotNull @Min(0) @Max(3000) Integer oneToFiveYears,
			@NotNull @Min(0) @Max(3000) Integer fiveYearsPlus) {
	}

	public int defaultReturnBps(GoalHorizon horizon) {
		return switch (horizon) {
			case UNDER_ONE_YEAR -> returnBps.underOneYear();
			case ONE_TO_FIVE_YEARS -> returnBps.oneToFiveYears();
			case FIVE_YEARS_PLUS -> returnBps.fiveYearsPlus();
		};
	}

}
