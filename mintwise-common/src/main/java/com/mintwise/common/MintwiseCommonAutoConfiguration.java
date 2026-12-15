package com.mintwise.common;

import com.mintwise.common.correlation.CorrelationIdFilter;
import com.mintwise.common.error.GlobalExceptionHandler;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;

/**
 * Registers this library's beans in every service that has the library on its classpath.
 * <p>
 * Services don't component-scan {@code com.mintwise.common}. Instead, Spring Boot reads the file
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports} from
 * every jar at startup and loads the classes listed there, this one included. Spring Boot's own
 * starters work the same way.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = Type.SERVLET)
public class MintwiseCommonAutoConfiguration {

	/** Spring Boot registers every Filter bean with the embedded server automatically. */
	@Bean
	public CorrelationIdFilter correlationIdFilter() {
		return new CorrelationIdFilter();
	}

	@Bean
	public GlobalExceptionHandler globalExceptionHandler() {
		return new GlobalExceptionHandler();
	}

}
