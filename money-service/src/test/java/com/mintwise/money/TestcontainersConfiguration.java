package com.mintwise.money;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		// Same image as compose.yaml, so tests run the same Postgres version with pgvector installed.
		// pgvector's image is Postgres plus an extension, so we declare it a compatible substitute.
		DockerImageName image = DockerImageName.parse("pgvector/pgvector:pg17")
				.asCompatibleSubstituteFor("postgres");
		// Same database name as compose.yaml.
		return new PostgreSQLContainer(image).withDatabaseName("money");
	}

}
