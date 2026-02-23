package com.xrs.parking.gateway.reporting.api.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Springdoc / OpenAPI configuration.
 *
 * <p>
 * Declares OAuth2 client-credentials security and documents the key endpoints.
 * </p>
 */
@Configuration
public class OpenApiConfig {

        @Value("${openapi.server-url:http://localhost:8087}")
        private String serverUrl;

        @Value("${openapi.oauth.token-url:https://auth.example.com/oauth2/token}")
        private String tokenUrl;

        @Bean
        public OpenAPI reportingOpenApi() {
                final String securitySchemeName = "oauth2ClientCredentials";

                var scheme = new SecurityScheme()
                                .type(SecurityScheme.Type.OAUTH2)
                                .flows(new OAuthFlows()
                                                .clientCredentials(new OAuthFlow()
                                                                .tokenUrl(tokenUrl)
                                                                .scopes(new Scopes()
                                                                                .addString("reports:read",
                                                                                                "Read report jobs and download links")
                                                                                .addString("reports:write",
                                                                                                "Create report jobs"))));

                return new OpenAPI()
                                .addServersItem(new Server().url(serverUrl))
                                .components(new Components()
                                                .addSecuritySchemes(securitySchemeName, scheme))
                                .addSecurityItem(new SecurityRequirement().addList(securitySchemeName))
                                .info(new Info()
                                                .title("Parking Financial Reporting API")
                                                .version("v1")
                                                .description("""
                                                                Asynchronous financial reports for parking operators:
                                                                - POST /v1/reports to create a job (requires scope reports:write)
                                                                - GET  /v1/reports/{jobId} to fetch status & presigned download URL (requires reports:read)
                                                                """)
                                                .contact(new Contact().name("Reporting Platform")
                                                                .email("platform@example.com")))
                                .externalDocs(new ExternalDocumentation()
                                                .description("Operator onboarding guide")
                                                .url("https://example.com/docs/operators"));
        }
}
