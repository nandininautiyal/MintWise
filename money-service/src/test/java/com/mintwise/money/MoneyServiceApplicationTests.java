package com.mintwise.money;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles({ "dev", "test" })
class MoneyServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
