package com.mintwise.assistant.config;

import com.mintwise.assistant.knowledge.domain.Chunker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The one Chunker that everything uses, so the ingest and the dev pages can't cut the text differently.
 * Chunker itself is plain Java and knows nothing about Spring or properties.
 */
@Configuration(proxyBeanMethods = false)
public class ChunkerConfig {

	@Bean
	Chunker chunker(@Value("${mintwise.chunking.min-tokens}") int minTokens,
			@Value("${mintwise.chunking.max-tokens}") int maxTokens) {
		return new Chunker(minTokens, maxTokens);
	}

}
