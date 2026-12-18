package it.gov.pagopa.node.sentinel.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Validation parameters of the Entra ID access tokens.
 *
 * @param issuerUri expected {@code iss} claim
 * @param jwkSetUri URL of the signing keys
 * @param audiences accepted {@code aud} values (the API application id or id URI)
 * @param jwksTimeout connect and read timeout of the signing keys download
 */
@Validated
@ConfigurationProperties("sentinel.security")
record SecurityProperties(
    @NotBlank String issuerUri,
    @NotBlank String jwkSetUri,
    @NotEmpty List<String> audiences,
    @NotNull Duration jwksTimeout) {}

