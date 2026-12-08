package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "sanmibuh")
public record TimezoneProperties(
    @DefaultValue(TimezoneProperties.DEFAULT_TIMEZONE) String timezone) {

  static final String DEFAULT_TIMEZONE = "UTC";
}
