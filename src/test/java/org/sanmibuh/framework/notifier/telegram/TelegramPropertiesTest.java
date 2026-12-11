package org.sanmibuh.framework.notifier.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;

import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

class TelegramPropertiesTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
          .withBean(TelegramBotGateway.class, () -> mock(TelegramBotGateway.class))
          .withUserConfiguration(TelegramNotificationConfiguration.class);

  @Test
  void should_startUp_whenPropertiesAreValid() {
    runner.withPropertyValues(validProperties()).run(context -> then(context).hasNotFailed());
  }

  @ParameterizedTest
  @MethodSource("invalidProperties")
  void should_failStartup_whenPropertyIsMissingOrBlank(final String... properties) {
    runner.withPropertyValues(properties).run(context -> then(context).hasFailed());
  }

  private static Stream<Arguments> invalidProperties() {
    return Stream.of(
        Arguments.of(
            Named.of(
                "retry is missing",
                new String[] {
                  "sanmibuh.telegram.base-url=http://telegram.local",
                  "sanmibuh.telegram.bot-token=bot-token",
                  "sanmibuh.telegram.chat-id=chat-id",
                  "sanmibuh.telegram.admin-chat-id=admin-chat-id"
                })),
        Arguments.of(
            Named.of(
                "max-retries is negative", properties("sanmibuh.telegram.retry.max-retries=-1"))),
        Arguments.of(
            Named.of(
                "initial-interval is not positive",
                properties("sanmibuh.telegram.retry.initial-interval=0"))),
        Arguments.of(
            Named.of(
                "multiplier is below one", properties("sanmibuh.telegram.retry.multiplier=0.5"))),
        Arguments.of(
            Named.of(
                "max-interval is not positive",
                properties("sanmibuh.telegram.retry.max-interval=0"))),
        Arguments.of(
            Named.of(
                "initial-interval exceeds max-interval",
                properties(
                    "sanmibuh.telegram.retry.initial-interval=5001",
                    "sanmibuh.telegram.retry.max-interval=5000"))),
        Arguments.of(
            Named.of(
                "base-url is missing",
                new String[] {
                  "sanmibuh.telegram.bot-token=bot-token",
                  "sanmibuh.telegram.chat-id=chat-id",
                  "sanmibuh.telegram.admin-chat-id=admin-chat-id",
                  "sanmibuh.telegram.retry.max-retries=2",
                  "sanmibuh.telegram.retry.initial-interval=500",
                  "sanmibuh.telegram.retry.multiplier=2.0",
                  "sanmibuh.telegram.retry.max-interval=5000"
                })),
        Arguments.of(
            Named.of(
                "bot-token is missing",
                new String[] {
                  "sanmibuh.telegram.base-url=http://telegram.local",
                  "sanmibuh.telegram.chat-id=chat-id",
                  "sanmibuh.telegram.admin-chat-id=admin-chat-id",
                  "sanmibuh.telegram.retry.max-retries=2",
                  "sanmibuh.telegram.retry.initial-interval=500",
                  "sanmibuh.telegram.retry.multiplier=2.0",
                  "sanmibuh.telegram.retry.max-interval=5000"
                })),
        Arguments.of(
            Named.of(
                "chat-id is missing",
                new String[] {
                  "sanmibuh.telegram.base-url=http://telegram.local",
                  "sanmibuh.telegram.bot-token=bot-token",
                  "sanmibuh.telegram.admin-chat-id=admin-chat-id",
                  "sanmibuh.telegram.retry.max-retries=2",
                  "sanmibuh.telegram.retry.initial-interval=500",
                  "sanmibuh.telegram.retry.multiplier=2.0",
                  "sanmibuh.telegram.retry.max-interval=5000"
                })),
        Arguments.of(
            Named.of(
                "admin-chat-id is missing",
                new String[] {
                  "sanmibuh.telegram.base-url=http://telegram.local",
                  "sanmibuh.telegram.bot-token=bot-token",
                  "sanmibuh.telegram.chat-id=chat-id",
                  "sanmibuh.telegram.retry.max-retries=2",
                  "sanmibuh.telegram.retry.initial-interval=500",
                  "sanmibuh.telegram.retry.multiplier=2.0",
                  "sanmibuh.telegram.retry.max-interval=5000"
                })),
        Arguments.of(Named.of("base-url is blank", properties("sanmibuh.telegram.base-url=  "))),
        Arguments.of(Named.of("bot-token is blank", properties("sanmibuh.telegram.bot-token=  "))),
        Arguments.of(Named.of("chat-id is blank", properties("sanmibuh.telegram.chat-id=  "))),
        Arguments.of(
            Named.of("admin-chat-id is blank", properties("sanmibuh.telegram.admin-chat-id=  "))));
  }

  private static String[] validProperties() {
    return properties();
  }

  private static String[] properties(final String... overrides) {
    final var properties =
        Stream.concat(
                Stream.of(
                    "sanmibuh.telegram.base-url=http://telegram.local",
                    "sanmibuh.telegram.bot-token=bot-token",
                    "sanmibuh.telegram.chat-id=chat-id",
                    "sanmibuh.telegram.admin-chat-id=admin-chat-id",
                    "sanmibuh.telegram.retry.max-retries=2",
                    "sanmibuh.telegram.retry.initial-interval=500",
                    "sanmibuh.telegram.retry.multiplier=2.0",
                    "sanmibuh.telegram.retry.max-interval=5000"),
                Stream.of(overrides))
            .toList();
    return properties.toArray(String[]::new);
  }
}
