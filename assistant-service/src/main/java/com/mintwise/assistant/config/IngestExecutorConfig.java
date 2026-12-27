package com.mintwise.assistant.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** The background thread for ingests. One thread: runs wait their turn instead of sharing the CPU. */
@Configuration(proxyBeanMethods = false)
public class IngestExecutorConfig {

	/**
	 * {@code defaultCandidate = false}: injected only where it is asked for by name, so Spring Boot still
	 * creates its own general-purpose executor for everything else.
	 */
	@Bean(defaultCandidate = false)
	ThreadPoolTaskExecutor ingestExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(1);
		executor.setMaxPoolSize(1);
		executor.setThreadNamePrefix("ingest-");
		return executor;
	}

}
