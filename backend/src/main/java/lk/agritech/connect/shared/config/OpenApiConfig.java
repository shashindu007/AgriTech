package lk.agritech.connect.shared.config;

import java.util.List;
import java.util.stream.Stream;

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
import lk.agritech.connect.shared.error.ApiProblem;
import lk.agritech.connect.shared.error.ErrorCode;
import org.springdoc.core.customizers.OperationCustomizer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;

/**
 * What every endpoint has in common in the OpenAPI description served at
 * {@code /v3/api-docs}: the title, how to sign in, and the error format. Springdoc builds
 * the endpoints from the controllers; the frontend generates its TypeScript types from
 * the result (ADR-006).
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	static final String BEARER_AUTH = "bearerAuth";

	static final String PROBLEM = "Problem";

	@Bean
	OpenAPI agritechOpenApi() {
		return new OpenAPI()
			.info(new Info().title("AgriTech Connect API")
				.version("0.0.1")
				.description("REST API of AgriTech Connect, used by the website."))
			.components(new Components()
				.addSecuritySchemes(BEARER_AUTH,
						new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"))
				.addSchemas(PROBLEM, problemSchema())
				.addResponses(PROBLEM,
						new ApiResponse().description("Any error, always in this format")
							.content(new Content().addMediaType("application/problem+json",
									new MediaType().schema(new Schema<>().$ref(PROBLEM))))));
	}

	/**
	 * Every endpoint can answer with an error, and needs an access token when it has a
	 * {@code @PreAuthorize} rule.
	 */
	@Bean
	OperationCustomizer errorsAndSignIn() {
		return (operation, endpoint) -> {
			operation.getResponses().addApiResponse("default", new ApiResponse().$ref(PROBLEM));
			if (needsSignIn(endpoint)) {
				operation.addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
			}
			return operation;
		};
	}

	private static boolean needsSignIn(HandlerMethod endpoint) {
		return endpoint.hasMethodAnnotation(PreAuthorize.class)
				|| AnnotatedElementUtils.hasAnnotation(endpoint.getBeanType(), PreAuthorize.class);
	}

	/** The format that {@link ApiProblem} builds. */
	private static Schema<?> problemSchema() {
		List<String> codes = Stream.of(ErrorCode.values()).map(Enum::name).toList();
		Schema<?> invalidField = new ObjectSchema().addProperty("field", new StringSchema())
			.addProperty("message", new StringSchema());
		return new ObjectSchema().addProperty("status", new IntegerSchema())
			.addProperty("title", new StringSchema())
			.addProperty("detail", new StringSchema().description("A short English message for the user"))
			.addProperty(ApiProblem.CODE, new StringSchema()._enum(codes))
			.addProperty(ApiProblem.ERRORS,
					new ArraySchema().items(invalidField).description("Only for VALIDATION_FAILED: one for each field"))
			.required(List.of("status", "title", "detail", ApiProblem.CODE));
	}

}
