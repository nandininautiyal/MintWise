package com.mintwise.assistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** {@code @ConfigurationPropertiesScan}: finds {@code @ConfigurationProperties} records such as CorpusProperties. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AssistantServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(AssistantServiceApplication.class, args);
	}

}
