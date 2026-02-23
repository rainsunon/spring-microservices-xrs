package com.xrs.parking.gateway.reporting.api.controller;

import com.xrs.parking.gateway.reporting.api.security.TenantContext;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.info.GitProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Lightweight application endpoints for liveness/info and quick diagnostics.
 *
 * <p>
 * Routes (public/permitAll is recommended in SecurityConfig):
 * <ul>
 * <li><b>GET /v1/app/ping</b> – simple liveness probe; echoes current tenant if
 * resolved</li>
 * <li><b>HEAD /v1/app/ping</b> – head-only variant for LBs</li>
 * <li><b>GET /v1/app/info</b> – build/git metadata for operators
 * (non-sensitive)</li>
 * </ul>
 *
 * <p>
 * Notes:
 * <ul>
 * <li>Does not expose secrets or environment internals; use Actuator for deeper
 * diagnostics.</li>
 * <li>Build/Git properties are optional and appear when Gradle tasks/plugins
 * populate them.</li>
 * <li>Tenant is surfaced from {@link TenantContext} if a resolver filter
 * populated it.</li>
 * </ul>
 */
@RestController
@RequestMapping("/v1/app")
public class AppApi {

    private final Optional<BuildProperties> build;
    private final Optional<GitProperties> git;

    public AppApi(Optional<BuildProperties> build, Optional<GitProperties> git) {
        this.build = build;
        this.git = git;
    }

    /** Simple liveness ping. Useful for uptime checks and quick smoke tests. */
    @GetMapping("/ping")
    public Map<String, Object> ping() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pong", true);
        m.put("ts", Instant.now().toString());
        TenantContext.tenantId().ifPresent(t -> m.put("tenantId", t));
        build.ifPresent(b -> {
            m.put("app", b.getName());
            m.put("version", b.getVersion());
        });
        return m;
    }

    /** Same as GET /ping but for HEAD probes (no body). */
    @RequestMapping(value = "/ping", method = RequestMethod.HEAD)
    public ResponseEntity<Void> pingHead() {
        return ResponseEntity.ok().build();
    }

    /**
     * Returns build and git metadata suitable for UI footers and operator
     * diagnostics.
     * Populate via:
     * 
     * <pre>
     *   // Gradle (reporting-api/build.gradle)
     *   springBoot { buildInfo() }
     *   // and a git properties plugin if you want GitProperties
     * </pre>
     */
    @GetMapping("/info")
    public Map<String, Object> info() {
        Map<String, Object> m = new LinkedHashMap<>();
        build.ifPresent(b -> {
            m.put("name", b.getName());
            m.put("version", b.getVersion());
            m.put("buildTime", b.getTime().toString());
            m.put("group", b.getGroup());
            m.put("artifact", b.getArtifact());
        });
        git.ifPresent(g -> {
            m.put("gitCommitId", g.getShortCommitId());
            m.put("gitBranch", g.getBranch());
        });
        m.putIfAbsent("version", "dev");
        m.put("serverTime", Instant.now().toString());
        TenantContext.tenantId().ifPresent(t -> m.put("tenantId", t));
        return m;
    }
}
