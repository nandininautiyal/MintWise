package com.mintwise.money.config;

import java.util.Map;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The parts of the OpenAPI spec that springdoc can't work out from the controllers: the title,
 * how to authenticate, and the shared error responses.
 * <p>
 * springdoc builds the spec (at {@code /v3/api-docs}) from the controllers and starts from this
 * {@link OpenAPI} object. It is switched on only in the dev profile; see application.properties.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

	private static final String BEARER = "bearerAuth";

	private static final String PROBLEM = "#/components/schemas/Problem";

	private static final String RESPONSES = "#/components/responses/";

	private static final String UNAUTHORIZED = RESPONSES + "Unauthorized";

	@Bean
	OpenAPI mintwiseOpenApi() {
		return new OpenAPI()
			.info(new Info().title("MintWise money-service API")
				.version("v1")
				.description("Expenses, spending summaries and savings goals. Amounts are integers in paise "
						+ "(100 paise = Rs 1); dates are YYYY-MM-DD. Every endpoint acts only on the user named "
						+ "in the token."))
			.components(new Components()
				// The "Authorize" button in Swagger UI: paste a token, and every request sends
				// "Authorization: Bearer <token>".
				.addSecuritySchemes(BEARER, new SecurityScheme().type(SecurityScheme.Type.HTTP)
					.scheme("bearer")
					.bearerFormat("JWT")
					.description("In dev: POST /dev/token with {\"subject\":\"any-name\"} and paste accessToken here."))
				.addSchemas("Problem", problemSchema())
				.addResponses("BadRequest", problem("Request validation failed (code VALIDATION_FAILED)"))
				.addResponses("Unauthorized", problem("Missing, invalid or expired token (code UNAUTHENTICATED)"))
				.addResponses("NotFound",
						problem("Not found, or owned by another user (code NOT_FOUND; never 403, so IDs can't be probed)"))
				.addResponses("Conflict",
						problem("The record changed since you read it; reload and retry (code VERSION_CONFLICT)")))
			// Every operation needs the token.
			.addSecurityItem(new SecurityRequirement().addList(BEARER));
	}

	/**
	 * Runs once per endpoint while springdoc builds the spec. Adds 401 to every endpoint (each
	 * needs a token) and, for each status in the method's {@link ApiErrors}, a pointer to the
	 * shared response defined above.
	 */
	@Bean
	OperationCustomizer sharedErrorResponses() {
		return (operation, handlerMethod) -> {
			ApiErrors errors = handlerMethod.getMethodAnnotation(ApiErrors.class);
			if (errors != null) {
				for (int status : errors.value()) {
					operation.getResponses().addApiResponse(String.valueOf(status), sharedResponse(status));
				}
			}
			operation.getResponses().addApiResponse("401", new ApiResponse().$ref(UNAUTHORIZED));
			return operation;
		};
	}

	private static ApiResponse sharedResponse(int status) {
		String name = switch (status) {
			case 400 -> "BadRequest";
			case 404 -> "NotFound";
			case 409 -> "Conflict";
			default -> throw new IllegalArgumentException("@ApiErrors has no shared response for status " + status);
		};
		return new ApiResponse().$ref(RESPONSES + name);
	}

	private static ApiResponse problem(String description) {
		return new ApiResponse().description(description)
			.content(new Content().addMediaType("application/problem+json",
					new MediaType().schema(new Schema<>().$ref(PROBLEM))));
	}

	/** The RFC 9457 problem-details body from mintwise-common's GlobalExceptionHandler. */
	@SuppressWarnings("rawtypes")
	private static Schema<?> problemSchema() {
		Map<String, Schema> fieldError = Map.of("field", new StringSchema(), "message", new StringSchema());
		return new ObjectSchema().description("RFC 9457 problem details, plus a stable code and the correlation ID")
			.addProperty("type", new StringSchema().example("https://mintwise.dev/errors/validation-failed"))
			.addProperty("title", new StringSchema().example("Request validation failed"))
			.addProperty("status", new IntegerSchema().example(400))
			.addProperty("detail", new StringSchema().example("targetDate must be in the future"))
			.addProperty("instance", new StringSchema())
			.addProperty("code", new StringSchema().example("VALIDATION_FAILED"))
			.addProperty("correlationId", new StringSchema().example("c0a8012e-5f1b-4c1e-9a33-1f2d3c4b5a69"))
			.addProperty("errors", new ArraySchema().items(new ObjectSchema().properties(fieldError))
				.description("Each bad field, for Bean Validation failures"));
	}

}
