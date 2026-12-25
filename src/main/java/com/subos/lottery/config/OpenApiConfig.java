package com.subos.lottery.config;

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
        String securitySchemeName = "ApiKeyAuth";
        String apiKeyHeader = appProperties.security().apiKeyHeader();

        return new OpenAPI()
                .info(new Info()
                        .title("SubOS Lottery Backend")
                        .version("1.0.0")
                        .description("Multi-tenant membership, ticket, billable metric, referral and real-time betting API.")
                        .contact(new Contact().name("SubOS Engineering")))
                .components(new Components().addSecuritySchemes(
                        securitySchemeName,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name(apiKeyHeader)
                ))
                .addSecurityItem(new SecurityRequirement().addList(securitySchemeName));
    }
}
