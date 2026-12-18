package it.gov.pagopa.node.sentinel.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/** Enables {@code @Retryable} and {@code @ConcurrencyLimit} on Spring beans. */
@Configuration
@EnableResilientMethods
class ResilienceConfig {}

