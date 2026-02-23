package com.xrs.parking.gateway.reporting.api.security;

import java.util.Optional;
import org.slf4j.MDC;

/**
 * Per-request tenant holder backed by a {@link ThreadLocal}.
 *
 * <p>
 * Usage:
 * 
 * <pre>{@code
 * try (var ignored = TenantContext.withTenant(tenantId)) {
 *     // inside this block, TenantContext.tenantId() is present
 *     serviceCall();
 * }
 * // automatically cleared at the end of try-with-resources
 * }</pre>
 *
 * <p>
 * The context is intended for the API layer and downstream services.
 * Controllers may still validate tenant explicitly when needed.
 * </p>
 */
public final class TenantContext {

    /** MDC key used for log correlation. */
    public static final String MDC_TENANT_KEY = "tenantId";

    /** Thread-local holder. */
    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    /**
     * Set the tenant id for the current thread. Prefer using
     * {@link #withTenant(String)}.
     * 
     * @param tenantId non-null tenant identifier
     */
    public static void set(String tenantId) {
        CURRENT.set(tenantId);
        MDC.put(MDC_TENANT_KEY, tenantId);
    }

    /** @return Optional tenant id bound to the current thread. */
    public static Optional<String> tenantId() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** Clear the current thread's tenant and MDC entry. */
    public static void clear() {
        CURRENT.remove();
        MDC.remove(MDC_TENANT_KEY);
    }

    /**
     * Bind a tenant id for the current thread and return an {@link AutoCloseable}
     * that clears it automatically (ideal for try-with-resources).
     */
    public static TenantScope withTenant(String tenantId) {
        set(tenantId);
        return new TenantScope();
    }

    /** Auto-closeable scope that clears this thread's tenant on close(). */
    public static final class TenantScope implements AutoCloseable {
        private boolean closed = false;

        private TenantScope() {
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                TenantContext.clear();
            }
        }
    }
}
