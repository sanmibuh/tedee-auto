package org.sanmibuh.framework.bot.telegram;

import java.time.Duration;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

@ExtendWith(SoftAssertionsExtension.class)
class TelegramLoggingPropertiesTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
          .withUserConfiguration(EnableTelegramLoggingProperties.class);

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_bindDefaults_whenPropertiesAreNotProvided() {
    runner.run(context -> {
      final var sut = context.getBean(TelegramLoggingProperties.class);
      softly.then(sut.minLevel()).isEqualTo(LogLevel.WARN);
      softly.then(sut.cooldown()).isEqualTo(Duration.ofSeconds(60));
    });
  }

  @EnableConfigurationProperties(TelegramLoggingProperties.class)
  private static final class EnableTelegramLoggingProperties {}
}
