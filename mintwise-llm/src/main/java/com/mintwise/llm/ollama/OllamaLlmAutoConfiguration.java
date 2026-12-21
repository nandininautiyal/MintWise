package com.mintwise.llm.ollama;

import com.mintwise.llm.LlmClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Registers the Ollama {@link LlmClient}, but only when the service sets
 * {@code mintwise.llm.provider=ollama}. With any other value (tests use {@code none} and add a
 * FakeLlmClient; Bedrock comes later with {@code bedrock}) this class adds nothing.
 * <p>
 * Loaded through META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports,
 * like mintwise-common's auto-configuration: services don't component-scan library packages.
 */
@AutoConfiguration
@ConditionalOnProperty(name = "mintwise.llm.provider", havingValue = "ollama")
@EnableConfigurationProperties(OllamaProperties.class)
public class OllamaLlmAutoConfiguration {

	@Bean
	LlmClient ollamaLlmClient(OllamaProperties properties) {
		return OllamaLlmClient.create(properties);
	}

}
