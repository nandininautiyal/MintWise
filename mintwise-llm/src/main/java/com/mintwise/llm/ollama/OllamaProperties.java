package com.mintwise.llm.ollama;

import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for the Ollama client, bound from {@code mintwise.llm.ollama.*}. The values live in the
 * service's application.properties; there are no defaults here, so a missing setting stops startup
 * instead of silently using a guess.
 *
 * @param baseUrl where Ollama listens, for example {@code http://localhost:11434}
 * @param chatModel for example {@code qwen3.5:4b}
 * @param embeddingModel for example {@code qwen3-embedding:0.6b}
 * @param temperature 0.1: low, so answers stay close to the sources
 * @param keepAlive how long Ollama keeps a model in memory after a call, for example {@code 30m}
 * @param numCtx context window in tokens. Set explicitly, because Ollama's default depends on the
 *        version and on how much GPU memory there is
 * @param queryInstruction the task sentence put in front of search questions ({@link QueryInstruction})
 * @param connectTimeout how long to wait for a connection to Ollama
 * @param readTimeout how long to wait for Ollama's answer. Must cover loading a model on the first
 *        call plus reading the prompt and writing the reply on a CPU
 */
@ConfigurationProperties("mintwise.llm.ollama")
public record OllamaProperties(String baseUrl, String chatModel, String embeddingModel, Double temperature,
		String keepAlive, Integer numCtx, String queryInstruction, Duration connectTimeout, Duration readTimeout) {

	public OllamaProperties {
		Objects.requireNonNull(baseUrl, "mintwise.llm.ollama.base-url is not set");
		Objects.requireNonNull(chatModel, "mintwise.llm.ollama.chat-model is not set");
		Objects.requireNonNull(embeddingModel, "mintwise.llm.ollama.embedding-model is not set");
		Objects.requireNonNull(temperature, "mintwise.llm.ollama.temperature is not set");
		Objects.requireNonNull(keepAlive, "mintwise.llm.ollama.keep-alive is not set");
		Objects.requireNonNull(numCtx, "mintwise.llm.ollama.num-ctx is not set");
		Objects.requireNonNull(queryInstruction, "mintwise.llm.ollama.query-instruction is not set");
		Objects.requireNonNull(connectTimeout, "mintwise.llm.ollama.connect-timeout is not set");
		Objects.requireNonNull(readTimeout, "mintwise.llm.ollama.read-timeout is not set");
	}

}
