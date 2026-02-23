package com.xrs.parking.gateway.reporting.api.config;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;

import static java.util.stream.Collectors.toSet;

/**
 * Security configuration for the public Reporting API.
 *
 * <p>
 * Key principles:
 * <ul>
 * <li>OAuth2 Resource Server with JWT validation (Keycloak/Auth0/Cognito).</li>
 * <li>Scope-based authorization (authorities prefixed with
 * {@code SCOPE_}).</li>
 * <li>CORS is configurable via properties; default: no wildcard.</li>
 * <li>Stateless; CSRF disabled for token-based auth.</li>
 * </ul>
 *
 * Expected scopes:
 * <ul>
 * <li><b>reports:write</b> → create report jobs</li>
 * <li><b>reports:read</b> → read job status / get presigned URL</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    @Value("${security.cors.allowed-origins:}")
    private Optional<String> corsAllowedOrigins; // comma-separated

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(request -> {
                    CorsConfiguration cfg = new CorsConfiguration();
                    cfg.setAllowCredentials(false);
                    corsAllowedOrigins
                            .map(v -> Stream.of(v.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList())
                            .ifPresent(cfg::setAllowedOrigins);
                    cfg.setAllowedMethods(Stream.of("GET", "POST", "OPTIONS").toList());
                    cfg.setAllowedHeaders(
                            Stream.of("Authorization", "Content-Type", "X-Tenant-Id", "Idempotency-Key").toList());
                    return cfg;
                }))
                .authorizeHttpRequests(reg -> reg
                        // OpenAPI & health
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**", "/actuator/health/**")
                        .permitAll()
                        // Write endpoints (create report jobs)
                        .requestMatchers(HttpMethod.POST, "/v1/reports/**").hasAuthority("SCOPE_reports:write")
                        // Read endpoints (job status & presigned links)
                        .requestMatchers(HttpMethod.GET, "/v1/reports/**").hasAuthority("SCOPE_reports:read")
                        // default: deny
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter())));

        return http.build();
    }

    /**
     * Converts JWT scopes/claims into Spring Security authorities.
     * <p>
     * Supports both {@code scope}/{@code scp} and RFC-standard {@code scope}
     * string.
     * </p>
     */
    @Bean
    JwtAuthenticationConverter jwtAuthConverter() {
        var conv = new JwtAuthenticationConverter();
        conv.setJwtGrantedAuthoritiesConverter(jwt -> {
            var scopes = Stream.concat(
                    streamClaim(jwt, "scope"), // "scope": "a b c"
                    Stream.concat(
                            streamClaim(jwt, "scp"), // "scp": ["a","b"]
                            streamClaim(jwt, "scopes") // "scopes": ["a","b"]
            )).collect(toSet());

            return scopes.stream()
                    .map(s -> (GrantedAuthority) () -> "SCOPE_" + s)
                    .collect(toSet());
        });
        return conv;
    }

    private Stream<String> streamClaim(Jwt jwt, String name) {
        Object raw = jwt.getClaims().get(name);
        if (raw == null)
            return Stream.empty();
        if (raw instanceof String s)
            return Stream.of(s.split(" ")).map(String::trim).filter(v -> !v.isEmpty());
        if (raw instanceof Collection<?> c)
            return c.stream().map(Object::toString);
        return Stream.empty();
    }

    /**
     * Optionally extract a tenant ID from a JWT claim.
     * <p>
     * Keep this helper around if you wire a TenantContext later; here we simply
     * show how to resolve it.
     * </p>
     */
    public static Optional<String> resolveTenant(Jwt jwt) {
        Map<String, Object> claims = jwt.getClaims();
        for (String key : new String[] { "tenant_id", "tenant", "realm", "organization" }) {
            Object v = claims.get(key);
            if (v != null)
                return Optional.of(v.toString());
        }
        return Optional.empty();
    }
}
