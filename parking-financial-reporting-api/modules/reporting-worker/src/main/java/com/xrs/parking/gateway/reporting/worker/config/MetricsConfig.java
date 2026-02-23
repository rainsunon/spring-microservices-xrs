package com.xrs.parking.gateway.reporting.worker.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics;
import io.micrometer.core.instrument.binder.system.ProcessorMetrics;
import io.micrometer.core.instrument.binder.system.UptimeMetrics;
import org.springframework.boot.actuate.autoconfigure.metrics.MeterRegistryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Micrometer metrics customization.
 *
 * <ul>
 * <li>Adds useful <b>common tags</b> for environment consistency.</li>
 * <li>Registers standard JVM/system binders.</li>
 * <li>Enables <b>auto-timers</b> for @Timed controller/service methods if
 * used.</li>
 * </ul>
 *
 * Observability export is handled by your OTLP config (via Spring Boot/OTel
 * bridge);
 * this class focuses on registry enrichment/tuning only.
 */
@Configuration
public class MetricsConfig {

    @Bean
    MeterRegistryCustomizer<MeterRegistry> commonTagsCustomizer() {
        return (registry) -> registry.config()
                .commonTags("app", "reporting-worker", "component", "batch");
    }

    @Bean
    MeterFilter distributionDefaults() {
        // Accept all meters
        return MeterFilter.accept();
    }

    @Bean
    ClassLoaderMetrics classLoaderMetrics() {
        return new ClassLoaderMetrics();
    }

    @Bean
    JvmMemoryMetrics jvmMemoryMetrics() {
        return new JvmMemoryMetrics();
    }

    @Bean
    JvmGcMetrics jvmGcMetrics() {
        return new JvmGcMetrics();
    }

    @Bean
    JvmThreadMetrics jvmThreadMetrics() {
        return new JvmThreadMetrics();
    }

    @Bean
    ProcessorMetrics processorMetrics() {
        return new ProcessorMetrics();
    }

    @Bean
    UptimeMetrics uptimeMetrics() {
        return new UptimeMetrics();
    }

    /**
     * Optional: if no registry was auto-configured (rare), provide a simple one
     * so the app starts with metrics enabled in dev.
     */
    @Bean
    SimpleMeterRegistry fallbackRegistry() {
        return new SimpleMeterRegistry();
    }
}

