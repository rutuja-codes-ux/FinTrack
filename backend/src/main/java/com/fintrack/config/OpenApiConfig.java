package com.fintrack.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures OpenAPI 3 / Swagger UI metadata and JWT Bearer security scheme.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI finTrackOpenAPI() {
        final String schemeName = "bearerAuth";
        return new OpenAPI()
            .info(new Info()
                .title("FinTrack Personal Finance & Expense Tracker API")
                .version("1.0.0")
                .description("Production-grade REST API for multi-account expense tracking, budgets, analytics, recurring schedules, savings goals, and split ledgers.")
                .contact(new Contact().name("FinTrack Engineering").email("engineering@fintrack.local")))
            .addSecurityItem(new SecurityRequirement().addList(schemeName))
            .components(new Components()
                .addSecuritySchemes(schemeName, new SecurityScheme()
                    .name(schemeName)
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")));
    }
}
