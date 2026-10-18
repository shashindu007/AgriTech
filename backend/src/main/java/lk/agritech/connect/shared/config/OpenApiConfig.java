package lk.agritech.connect.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Title and security scheme of the OpenAPI description served at {@code /v3/api-docs}.
 * Springdoc builds the endpoints from the controllers; the frontend generates its
 * TypeScript types from the result (ADR-006).
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	static final String BEARER_AUTH = "bearerAuth";

	@Bean
	OpenAPI agritechOpenApi() {
		return new OpenAPI()
			.info(new Info().title("AgriTech Connect API")
				.version("0.0.1")
				.description("REST API of AgriTech Connect, used by the website."))
			.components(new Components().addSecuritySchemes(BEARER_AUTH,
					new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
	}

}
