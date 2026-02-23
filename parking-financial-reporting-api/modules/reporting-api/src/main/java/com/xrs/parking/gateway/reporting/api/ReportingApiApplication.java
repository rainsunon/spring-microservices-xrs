package com.xrs.parking.gateway.reporting.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Reporting API application entrypoint.
 * <p>
 * Keep this class in the root package (com.xrs.parking.gateway.reporting.api)
 * so Spring’s component scan discovers controllers, configs, and filters
 * beneath it.
 * </p>
 */
@SpringBootApplication
public class ReportingApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReportingApiApplication.class, args);
    }
}
