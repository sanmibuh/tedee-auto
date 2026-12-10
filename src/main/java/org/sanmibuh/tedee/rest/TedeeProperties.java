package org.sanmibuh.tedee.rest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import org.sanmibuh.framework.resilience.RetryProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sanmibuh.rest.tedee")
public record TedeeProperties(
    @NotNull URI baseUrl,
    @NotBlank String apiKey,
    @NotBlank String callbackSecret,
    @Valid @NotNull RetryProperties retry) {

  public static final String INTEGRATION = "tedee";

  @AssertTrue(message = "baseUrl must be an absolute URL with a host")
  boolean isBaseUrlValid() {
    return baseUrl.isAbsolute() && baseUrl.getHost() != null;
  }
}
