package com.mintwise.money.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The application's clock, on India's calendar.
 * <p>
 * Servers run in UTC, but "this month" must mean the user's month: at 02:00 IST on 1 December it
 * is still November in UTC. Code that needs "today" asks for this bean instead of calling
 * {@code LocalDate.now()}, so unit tests can pass a fixed clock and control "today".
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

	public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

	@Bean
	Clock clock() {
		return Clock.system(INDIA);
	}

}
