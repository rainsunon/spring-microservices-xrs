package com.xrs.parking.gateway.reporting.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xrs.parking.gateway.reporting.api.config.SecurityConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Resolves the tenant for every request and binds it to {@link TenantContext}.
 *
 * <p>
 * Resolution order:
 * </p>
 * <ol>
 * <li>JWT claims (see {@link SecurityConfig#resolveTenant(Jwt)})</li>
 * <li>Fallback header (configurable, defaults to {@code X-Tenant-Id})</li>
 * </ol>
 *
 * <p>
 * Behavior:
 * </p>
 * <ul>
 * <li>If a tenant is found → it’s set in {@link TenantContext} for the duration
 * of the request.</li>
 * <li>If no tenant is found and enforcement is enabled → returns 400 RFC-7807
 * JSON.</li>
 * <li>If no tenant is found and enforcement is disabled → proceeds without
 * binding a tenant.</li>
 * </ul>
 *
 * <p>
 * Note: Controllers may still perform explicit tenant checks; this filter
 * primarily
 * exists to make tenant available to service/repository layers and to MDC logs.
 * </p>
 */
@Component
@Order( /* early but after security context is established */ /* default low value */ )
public class TenantResolverFilter extends OncePerRequestFilter {

    private final ObjectMapper objectMapper;

    /**
     * Header name used as fallback when JWT does not carry a tenant id.
     * Configured in <code>application.yml</code> as <code>tenancy.header</code>.
     */
    @Value("${tenancy.header:X-Tenant-Id}")
    private String tenancyHeaderName;

    /**
     * Whether missing tenant should cause an error response (400).
     * Configure with <code>tenancy.enforce</code>, default <code>true</code>.
     */
    @Value("${tenancy.enforce:true}")
    private boolean enforceTenant;

    public TenantResolverFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        // Resolve tenant either from JWT or from a configured header
        Optional<String> tenant = resolveFromJwt().or(() -> resolveFromHeader(request));

        if (tenant.isEmpty() && enforceTenant && shouldEnforceForPath(request)) {
            // Return RFC 7807 error when tenant is required but missing
            ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
            pd.setTitle("Missing tenant");
            pd.setDetail("Tenant could not be resolved from JWT or " + tenancyHeaderName + " header.");
            pd.setProperty("timestamp", Instant.now().toString());
            pd.setProperty("path", request.getRequestURI());

            response.setStatus(HttpStatus.BAD_REQUEST.value());
            response.setContentType("application/problem+json");
            objectMapper.writeValue(response.getOutputStream(), toProblemMap(pd));
            return;
        }

        // Bind tenant to ThreadLocal for downstream use
        try (var ignored = tenant.map(TenantContext::withTenant).orElse(null)) {
            filterChain.doFilter(request, response);
        } finally {
            // If withTenant wasn't used (tenant empty), ensure context is clear
            TenantContext.clear();
        }
    }

    /**
     * Enforce only for application endpoints. We typically do not require a tenant
     * for actuator health or OpenAPI endpoints.
     */
    private boolean shouldEnforceForPath(HttpServletRequest req) {
        String p = req.getRequestURI();
        return !(p.startsWith("/actuator")
                || p.startsWith("/v3/api-docs")
                || p.startsWith("/swagger-ui"));
    }

    private Optional<String> resolveFromJwt() {
        Authentication auth = SecurityContextHolder.getContext() != null
                ? SecurityContextHolder.getContext().getAuthentication()
                : null;
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return SecurityConfig.resolveTenant(jwt);
        }
        return Optional.empty();
    }

    private Optional<String> resolveFromHeader(HttpServletRequest req) {
        String v = req.getHeader(tenancyHeaderName);
        if (StringUtils.hasText(v)) {
            return Optional.of(v.trim());
        }
        return Optional.empty();
    }

    /**
     * Convert Spring's {@link ProblemDetail} to a stable JSON map for writing.
     * (Avoids mixing framework internals with our wire contract.)
     */
    private Map<String, Object> toProblemMap(ProblemDetail pd) {
        return Map.of(
                "type", nullable(pd.getType() == null ? null : pd.getType().toString()),
                "title", pd.getTitle(),
                "status", pd.getStatus(),
                "detail", pd.getDetail(),
                "instance", nullable(pd.getInstance() == null ? null : pd.getInstance().toString()),
                "timestamp",
                pd.getProperties() != null ? pd.getProperties().getOrDefault("timestamp", Instant.now().toString())
                        : Instant.now().toString());
    }

    private static @Nullable Object nullable(Object v) {
        return v;
    }
}
