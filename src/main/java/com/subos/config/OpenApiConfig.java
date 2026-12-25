package com.subos.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI subosOpenApi(AppProperties appProperties) {
        String apiKeySchemeName = "ApiKeyAuth";
        String bearerSchemeName = "BearerAuth";
        String apiKeyHeader = appProperties.security().apiKeyHeader();

        return new OpenAPI()
                .info(new Info()
                        .title("SubOS")
                        .version("1.0.0")
                        .description("Multi-tenant membership, billable metric, wallet, referral and real-time event API.")
                        .contact(new Contact().name("SubOS Engineering")))
                .components(new Components()
                        .addSecuritySchemes(
                                apiKeySchemeName,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .name(apiKeyHeader)
                        )
                        .addSecuritySchemes(
                                bearerSchemeName,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                        ))
                .addSecurityItem(new SecurityRequirement().addList(apiKeySchemeName))
                .addSecurityItem(new SecurityRequirement().addList(bearerSchemeName));
    }
}
