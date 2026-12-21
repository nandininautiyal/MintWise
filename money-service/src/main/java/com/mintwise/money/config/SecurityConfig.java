package com.mintwise.money.config;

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
 * Security rules for every request, in every profile.
 * <p>
 * money-service is an OAuth2 resource server: it never sees passwords, it only checks the JWT
 * in the {@code Authorization: Bearer ...} header. The {@code JwtDecoder} that checks the token
 * comes from the active profile: {@link com.mintwise.money.dev.DevSecurityConfig} in dev, Cognito settings later in
 * aws. With no decoder at all, the app refuses to start rather than run unprotected.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	/**
	 * Order 2: Spring Security tries filter chains in order and uses the first whose matcher fits
	 * the request. This one fits every request, so any narrower chain (such as the dev token
	 * chain, order 1) must come before it.
	 */
	@Bean
	@Order(2)
	SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
			ProblemDetailsAuthenticationEntryPoint authenticationEntryPoint,
			ProblemDetailsAccessDeniedHandler accessDeniedHandler) {
		http.authorizeHttpRequests(auth -> auth
				// Health checks come from Docker or a load balancer, which have no token.
				.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
				// Service-to-service endpoints: only tokens with the "internal" scope.
				// Spring turns the token's scope claim "internal" into the authority SCOPE_internal.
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
			// CSRF attacks ride on cookies the browser sends automatically. We use no cookies,
			// only a header the caller must add on purpose, so CSRF protection is not needed.
			.csrf(csrf -> csrf.disable());
		return http.build();
	}

}
