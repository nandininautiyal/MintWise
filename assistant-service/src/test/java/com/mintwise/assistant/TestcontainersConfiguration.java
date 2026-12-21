package com.mintwise.assistant;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A throwaway Postgres for tests. {@code @ServiceConnection} makes Spring Boot connect to this
 * container (its URL, user, password and database name) instead of the spring.datasource.*
 * values in application-dev.properties.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		// Same image as compose.yaml, so tests run the same Postgres version with pgvector installed.
		DockerImageName image = DockerImageName.parse("pgvector/pgvector:pg17")
				.asCompatibleSubstituteFor("postgres");
		// The database this service owns.
		return new PostgreSQLContainer(image).withDatabaseName("knowledge");
	}

}
