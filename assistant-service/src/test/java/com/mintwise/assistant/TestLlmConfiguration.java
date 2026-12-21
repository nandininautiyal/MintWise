package com.mintwise.assistant;

import com.mintwise.llm.FakeLlmClient;
import com.mintwise.llm.LlmClient;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Gives tests a {@link FakeLlmClient} instead of Ollama. application-test.properties sets
 * {@code mintwise.llm.provider=none}, so this is the only LlmClient in a test's context.
 * Import it next to TestcontainersConfiguration in every {@code @SpringBootTest}.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestLlmConfiguration {

	@Bean
	LlmClient fakeLlmClient() {
		return new FakeLlmClient();
	}

}
