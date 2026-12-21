package com.mintwise.money;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * {@code @ConfigurationPropertiesScan}: finds {@code @ConfigurationProperties} records in this
 * package and below (such as GoalAssumptions) and turns them into beans filled from the properties.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class MoneyServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(MoneyServiceApplication.class, args);
	}

}
