package com.github.xrs.gateway.config;

import com.github.xrs.common.kafka.AppKafkaProperties;
import com.github.xrs.common.security.MultiTenantAuthzProperties;
import com.github.xrs.gateway.security.JwtProperties;
import com.github.xrs.gateway.security.ResourceServerJwtProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Registers config properties for the gateway.
 */
@AutoConfiguration
@EnableConfigurationProperties({
        JwtProperties.class,
        ResourceServerJwtProperties.class,
        MultiTenantAuthzProperties.class,
        AppKafkaProperties.class,
})
public class GatewayPropertiesAutoConfiguration {
    // no beans needed; we just register properties
}