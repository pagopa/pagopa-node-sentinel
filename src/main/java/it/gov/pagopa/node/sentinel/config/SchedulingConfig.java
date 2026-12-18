package it.gov.pagopa.node.sentinel.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables the scheduled jobs and their configuration. */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(RetentionProperties.class)
class SchedulingConfig {}

