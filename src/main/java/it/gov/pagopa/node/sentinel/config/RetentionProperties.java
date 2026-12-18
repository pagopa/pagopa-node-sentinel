package it.gov.pagopa.node.sentinel.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Row retention of the projection and of the anomalies.
 *
 * @param days retention in days (attempts and recipients carry their own expiry)
 * @param batchSize rows deleted per transaction
 * @param cron schedule of the retention job ({@code -} disables it)
 */
@Validated
@ConfigurationProperties("sentinel.retention")
public record RetentionProperties(@Positive int days, @Positive int batchSize, @NotBlank String cron) {}

