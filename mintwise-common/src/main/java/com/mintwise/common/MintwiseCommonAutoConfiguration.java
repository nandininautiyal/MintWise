package com.mintwise.common;

import com.mintwise.common.correlation.CorrelationIdFilter;
import com.mintwise.common.error.GlobalExceptionHandler;
import com.mintwise.common.security.ProblemDetailsAccessDeniedHandler;
import com.mintwise.common.security.ProblemDetailsAuthenticationEntryPoint;
import com.mintwise.common.security.SecurityExceptionHandler;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerExceptionResolver;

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

	/**
	 * Problem-details 401/403 handling, switched on only in services that use Spring Security.
	 * The condition names the class as a string: if Security is missing, Spring skips this
	 * configuration without ever loading the Security classes it mentions.
	 */
	@Configuration(proxyBeanMethods = false)
	@ConditionalOnClass(name = "org.springframework.security.web.AuthenticationEntryPoint")
	static class SecurityProblemDetailsConfiguration {

		@Bean
		SecurityExceptionHandler securityExceptionHandler() {
			return new SecurityExceptionHandler();
		}

		/**
		 * Spring MVC has more than one HandlerExceptionResolver bean; the one named
		 * "handlerExceptionResolver" is the combined resolver that consults the advices.
		 */
		@Bean
		ProblemDetailsAuthenticationEntryPoint problemDetailsAuthenticationEntryPoint(
				@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
			return new ProblemDetailsAuthenticationEntryPoint(resolver);
		}

		@Bean
		ProblemDetailsAccessDeniedHandler problemDetailsAccessDeniedHandler(
				@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
			return new ProblemDetailsAccessDeniedHandler(resolver);
		}

	}

}
