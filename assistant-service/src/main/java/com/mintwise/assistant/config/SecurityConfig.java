package com.mintwise.assistant.config;

import com.mintwise.common.security.ProblemDetailsAccessDeniedHandler;
import com.mintwise.common.security.ProblemDetailsAuthenticationEntryPoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security rules for every request, in every profile. Same rules as money-service's SecurityConfig.
 * <p>
 * assistant-service is an OAuth2 resource server: it only checks the JWT in the
 * {@code Authorization: Bearer ...} header. The {@code JwtDecoder} comes from the active profile:
 * {@link com.mintwise.assistant.dev.DevSecurityConfig} in dev, Cognito settings later in aws. With
 * no decoder at all, the app refuses to start rather than run unprotected.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	/**
	 * Order 2, like money-service, so a narrower chain added later (order 1) is tried first.
	 * This chain fits every request.
	 */
	@Bean
	@Order(2)
	SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
			ProblemDetailsAuthenticationEntryPoint authenticationEntryPoint,
			ProblemDetailsAccessDeniedHandler accessDeniedHandler) {
		http.authorizeHttpRequests(auth -> auth
				// Health checks come from Docker or a load balancer, which have no token.
				.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
				// Service-to-service endpoints (such as starting an ingest): "internal" scope only.
				.requestMatchers("/internal/**").hasAuthority("SCOPE_internal")
				// Everything else, including unknown URLs: any valid token.
				.anyRequest().authenticated())
			.oauth2ResourceServer(resourceServer -> resourceServer
				.jwt(Customizer.withDefaults())
				// Bad or expired token -> 401 problem details (from mintwise-common).
				.authenticationEntryPoint(authenticationEntryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			.exceptionHandling(exceptions -> exceptions
				// No token at all -> 401; valid token, missing scope -> 403.
				.authenticationEntryPoint(authenticationEntryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			// Every request carries its own token, so the server keeps no login session.
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			// No cookies, only a header the caller adds on purpose, so CSRF protection is not needed.
			.csrf(csrf -> csrf.disable());
		return http.build();
	}

}
