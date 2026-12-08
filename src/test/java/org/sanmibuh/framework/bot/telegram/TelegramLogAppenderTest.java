package org.sanmibuh.framework.bot.telegram;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.LogLevel;

@ExtendWith(MockitoExtension.class)
class TelegramLogAppenderTest {

  private static final Logger LOGGER =
      (Logger) LoggerFactory.getLogger("org.sanmibuh.tedee.SampleLogger");

  @Mock private TelegramBotGateway gateway;

  private TelegramLogAppender sut;

  @BeforeEach
  void setUp() {
    sut =
        new TelegramLogAppender(
            gateway,
            new TelegramLoggingProperties(LogLevel.WARN, Duration.ofSeconds(60)),
            Clock.systemUTC());
    sut.start();
  }

  @Test
  void should_sendFormattedMessageToAdminChat_whenEventIsWarnWithoutThrowable() {
    sut.doAppend(
        new LoggingEvent(
            Logger.class.getName(),
            LOGGER,
            Level.WARN,
            "Bridge callback failed: {}",
            null,
            new Object[] {"timeout"}));

    verify(gateway)
        .sendMessage("[WARN] org.sanmibuh.tedee.SampleLogger - Bridge callback failed: timeout");
  }

  @Test
  void should_includeThrowableInMessage_whenEventCarriesException() {
    sut.doAppend(
        new LoggingEvent(
            Logger.class.getName(),
            LOGGER,
            Level.ERROR,
            "Unexpected failure",
            new IllegalStateException("Bridge unreachable"),
            null));

    verify(gateway)
        .sendMessage(
            """
            [ERROR] org.sanmibuh.tedee.SampleLogger - Unexpected failure
            java.lang.IllegalStateException: Bridge unreachable\
            """);
  }

  @ParameterizedTest
  @ValueSource(strings = {"TRACE", "DEBUG", "INFO"})
  void should_ignoreEvent_whenLevelIsBelowDefaultWarnThreshold(final String levelName) {
    sut.doAppend(
        new LoggingEvent(
            Logger.class.getName(),
            LOGGER,
            Level.toLevel(levelName),
            "Routine message",
            null,
            null));

    verifyNoInteractions(gateway);
  }

  @Test
  void should_ignoreWarnEvent_whenMinLevelIsConfiguredToError() {
    final var errorOnlyAppender =
        new TelegramLogAppender(
            gateway,
            new TelegramLoggingProperties(LogLevel.ERROR, Duration.ofSeconds(60)),
            Clock.systemUTC());
    errorOnlyAppender.start();

    errorOnlyAppender.doAppend(
        new LoggingEvent(
            Logger.class.getName(), LOGGER, Level.WARN, "Warning message", null, null));

    verifyNoInteractions(gateway);
  }
}
