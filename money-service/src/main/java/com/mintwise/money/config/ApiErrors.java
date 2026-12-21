package com.mintwise.money.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The error statuses an endpoint can return, for the OpenAPI docs only (it changes nothing at
 * runtime). {@link OpenApiConfig} turns each status into the shared problem-details response:
 * <pre>
 * &#64;ApiErrors({ 400, 404, 409 })
 * </pre>
 * Supported: 400, 404, 409. 401 is added to every endpoint automatically.
 * <p>
 * Why not swagger's own {@code @ApiResponse}: as soon as a method has one, springdoc stops
 * documenting the success response (200 with its body) by itself, so every endpoint would need
 * that written out by hand too.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface ApiErrors {

	int[] value();

}
