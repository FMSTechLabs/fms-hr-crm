package com.fms.hr_crm.app.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI description of every endpoint, built by springdoc from the controllers, one group per area of the app.
 * Calls need the access token from POST /auth/login ("Authorize" in Swagger UI). Off in prod (application-prod.yaml).
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "bearer-jwt";

    @Bean
    public OpenAPI hrCrmOpenApi(@Value("${spring.application.name}") String name) {
        return new OpenAPI()
                .info(new Info().title("HR CRM API").version("v1")
                        .description(name + ": agency CRM, AI calling centre, billing and platform administration. "
                                + "Tenant data is always scoped by the token's tenant, never by a request parameter."))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    @Bean
    public GroupedOpenApi authApi() {
        return group("1-auth", "Sign-in and accounts", "/auth/**");
    }

    @Bean
    public GroupedOpenApi tenantApi() {
        return group("2-tenant", "Agency CRM and AI calling", "/api/tenant/**");
    }

    @Bean
    public GroupedOpenApi platformApi() {
        return group("3-platform", "Platform administration and billing", "/api/platform/**");
    }

    @Bean
    public GroupedOpenApi publicApi() {
        return group("4-public", "Public sign-up and plans", "/api/public/**");
    }

    @Bean
    public GroupedOpenApi notificationApi() {
        return group("5-notifications", "In-app notifications", "/api/notifications/**");
    }

    private static GroupedOpenApi group(String id, String name, String path) {
        return GroupedOpenApi.builder().group(id).displayName(name).pathsToMatch(path).build();
    }
}
