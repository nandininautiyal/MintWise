package com.mintwise.money;

import org.springframework.boot.SpringApplication;

public class TestMoneyServiceApplication {

	public static void main(String[] args) {
		SpringApplication.from(MoneyServiceApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
