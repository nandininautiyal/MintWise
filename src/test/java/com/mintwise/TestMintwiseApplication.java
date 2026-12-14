package com.mintwise;

import org.springframework.boot.SpringApplication;

public class TestMintwiseApplication {

	public static void main(String[] args) {
		SpringApplication.from(MintwiseApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
