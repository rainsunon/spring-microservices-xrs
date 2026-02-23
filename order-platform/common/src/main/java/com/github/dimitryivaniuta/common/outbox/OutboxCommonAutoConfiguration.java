package com.github.xrs.common.outbox;

import com.github.xrs.common.kafka.AppKafkaProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@AutoConfiguration
@EnableConfigurationProperties({
        OutboxPublisherProperties.class
})
public class OutboxCommonAutoConfiguration {
}
