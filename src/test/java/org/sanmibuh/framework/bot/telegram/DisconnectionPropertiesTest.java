package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

class DisconnectionPropertiesTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
          .withUserConfiguration(EnableDisconnectionProperties.class);

  @Test
  void should_bindDefaultThreshold_whenThresholdIsNotProvided() {
    runner.run(context -> {
      final var sut = context.getBean(DisconnectionProperties.class);
      then(sut.threshold()).isEqualTo(Duration.ofMinutes(5));
    });
  }

  @ParameterizedTest
  @ValueSource(strings = {"0s", "-1s"})
  void should_failStartup_whenThresholdIsNotPositive(final String threshold) {
    runner
        .withPropertyValues("sanmibuh.notification.disconnection.threshold=" + threshold)
        .run(context -> then(context).hasFailed());
  }

  @EnableConfigurationProperties(DisconnectionProperties.class)
  private static final class EnableDisconnectionProperties {}
}
