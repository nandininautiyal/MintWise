package com.mintwise.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

@Import({ TestcontainersConfiguration.class, TestLlmConfiguration.class })
@SpringBootTest
@ActiveProfiles({ "dev", "test" })
class AssistantServiceApplicationTests {

	@Autowired
	private DataSource dataSource;

	@Test
	void contextLoadsAndUsesKnowledgeDatabase() {
		String database = JdbcClient.create(dataSource).sql("SELECT current_database()").query(String.class).single();

		assertThat(database).isEqualTo("knowledge");
	}

}
