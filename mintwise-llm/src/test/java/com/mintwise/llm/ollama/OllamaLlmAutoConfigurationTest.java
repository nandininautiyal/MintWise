package com.mintwise.llm.ollama;

import static org.assertj.core.api.Assertions.assertThat;

import com.mintwise.llm.LlmClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * The Ollama client exists only when a service asks for it. ApplicationContextRunner starts a tiny
 * Spring context with just this auto-configuration: no web server, no database, no Ollama.
 */
class OllamaLlmAutoConfigurationTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(OllamaLlmAutoConfiguration.class));

	@Test
	void providerOllamaCreatesTheOllamaClient() {
		runner.withPropertyValues("mintwise.llm.provider=ollama", "mintwise.llm.ollama.base-url=http://localhost:11434",
				"mintwise.llm.ollama.chat-model=qwen3.5:4b", "mintwise.llm.ollama.embedding-model=qwen3-embedding:0.6b",
				"mintwise.llm.ollama.temperature=0.1", "mintwise.llm.ollama.keep-alive=30m",
				"mintwise.llm.ollama.num-ctx=4096", "mintwise.llm.ollama.query-instruction=Find tax rules",
				"mintwise.llm.ollama.connect-timeout=2s", "mintwise.llm.ollama.read-timeout=120s")
			.run(context -> {
				assertThat(context).hasSingleBean(LlmClient.class);
				assertThat(context.getBean(LlmClient.class)).isInstanceOf(OllamaLlmClient.class);
				assertThat(context.getBean(OllamaProperties.class).readTimeout().toSeconds()).isEqualTo(120);
			});
	}

	@Test
	void otherProviderCreatesNothing() {
		runner.withPropertyValues("mintwise.llm.provider=none").run(context -> assertThat(context).doesNotHaveBean(LlmClient.class));
	}

	@Test
	void noProviderCreatesNothing() {
		runner.run(context -> assertThat(context).doesNotHaveBean(LlmClient.class));
	}

	@Test
	void missingSettingStopsStartupWithItsName() {
		runner.withPropertyValues("mintwise.llm.provider=ollama").run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("mintwise.llm.ollama.base-url");
		});
	}

}
