package com.teamflow.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 / Swagger UI configuration for TeamFlow REST APIs.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI teamFlowOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TeamFlow API")
                        .version("v1")
                        .description("Enterprise Collaborative Task and Project Management SaaS REST API")
                        .contact(new Contact().name("TeamFlow Engineering")))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
