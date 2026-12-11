package org.sanmibuh.framework.notifier.telegram;

import jakarta.validation.constraints.AssertTrue;
import org.sanmibuh.framework.scheduling.CronValidator;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sanmibuh.notification.summary")
public record SummaryProperties(@DefaultValue("") String cron) {

  @AssertTrue(message = "cron must be a valid cron expression when configured")
  boolean isCronValid() {
    return cron.isBlank() || CronValidator.isValid(cron);
  }
}
