package org.sanmibuh.framework.notifier.telegram;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

class SummaryPropertiesTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
          .withUserConfiguration(EnableSummaryProperties.class);

  @Test
  void should_bindEmptyCron_whenCronIsNotProvided() {
    runner.run(context -> {
      final var sut = context.getBean(SummaryProperties.class);
      then(sut.cron()).isEmpty();
    });
  }

  @Test
  void should_bindCron_whenCronIsValid() {
    runner
        .withPropertyValues("sanmibuh.notification.summary.cron=0 0 9 * * *")
        .run(context ->
            then(context.getBean(SummaryProperties.class).cron()).isEqualTo("0 0 9 * * *"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"invalid", "0 0 9 * *"})
  void should_failStartup_whenCronIsInvalid(final String cron) {
    runner
        .withPropertyValues("sanmibuh.notification.summary.cron=" + cron)
        .run(context -> then(context).hasFailed());
  }

  @EnableConfigurationProperties(SummaryProperties.class)
  private static final class EnableSummaryProperties {}
}
