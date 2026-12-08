package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class TimezonePropertiesTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(EnableTimezoneProperties.class);

  @Test
  void should_bindTimezoneToUtc_whenTimezoneIsNotProvided() {
    runner.run(context -> {
      final var sut = context.getBean(TimezoneProperties.class);
      then(sut.timezone()).isEqualTo(TimezoneProperties.DEFAULT_TIMEZONE);
    });
  }

  @EnableConfigurationProperties(TimezoneProperties.class)
  private static final class EnableTimezoneProperties {}
}
