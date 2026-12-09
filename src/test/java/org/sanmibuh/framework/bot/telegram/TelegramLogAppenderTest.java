package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import ch.qos.logback.classic.AsyncAppender;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.LogLevel;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class TelegramLogAppenderTest {

  private static final Logger ROOT_LOGGER =
      (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
  private static final Logger LOGGER =
      (Logger) LoggerFactory.getLogger("org.sanmibuh.tedee.SampleLogger");

  @Mock private TelegramBotGateway gateway;

  @Mock(lenient = true)
  private Clock clock;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private TelegramLogAppender sut;

  @BeforeEach
  void setUp() {
    given(clock.instant()).willReturn(Instant.parse("2026-01-01T00:00:00Z"));
    sut =
        new TelegramLogAppender(
            gateway, new TelegramLoggingProperties(LogLevel.WARN, Duration.ofSeconds(60)), clock);
    sut.start();
  }

  @AfterEach
  void tearDown() {
    sut.stop();
  }

  @Nested
  class Formatting {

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
  }

  @Nested
  class LevelFiltering {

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

    @ParameterizedTest
    @EnumSource(
        value = LogLevel.class,
        names = {"ERROR", "FATAL"})
    void should_ignoreWarnEventAndForwardErrorEvent_whenMinLevelIsErrorOrFatal(
        final LogLevel minLevel) {
      final var errorOnlyAppender =
          new TelegramLogAppender(
              gateway, new TelegramLoggingProperties(minLevel, Duration.ofSeconds(60)), clock);
      errorOnlyAppender.start();

      errorOnlyAppender.doAppend(
          new LoggingEvent(
              Logger.class.getName(), LOGGER, Level.WARN, "Warning message", null, null));
      errorOnlyAppender.doAppend(
          new LoggingEvent(
              Logger.class.getName(), LOGGER, Level.ERROR, "Error message", null, null));

      verify(gateway).sendMessage("[ERROR] org.sanmibuh.tedee.SampleLogger - Error message");
      verify(gateway, times(1)).sendMessage(anyString());
      errorOnlyAppender.stop();
    }
  }

  @Nested
  class DeduplicationAndResilience {

    @Test
    void should_suppressDuplicateEventWithinCooldownAndForwardAfterCooldownExpires_whenRepeated() {
      final var start = Instant.parse("2026-01-01T00:00:00Z");
      given(clock.instant())
          .willReturn(start, start.plusSeconds(30), start.plusSeconds(59), start.plusSeconds(60));
      final var event =
          new LoggingEvent(
              Logger.class.getName(), LOGGER, Level.WARN, "Bridge disconnected", null, null);

      sut.doAppend(event);
      sut.doAppend(event);
      sut.doAppend(event);
      sut.doAppend(event);

      verify(gateway, times(2))
          .sendMessage("[WARN] org.sanmibuh.tedee.SampleLogger - Bridge disconnected");
    }

    @Test
    void should_suppressAlertsFromSameTemplateWithinCooldown_whenArgumentsOrThrowableVary() {
      sut.doAppend(
          new LoggingEvent(
              Logger.class.getName(),
              LOGGER,
              Level.WARN,
              "Failed to handle update {}",
              new IllegalStateException("Error 1"),
              new Object[] {10L}));
      sut.doAppend(
          new LoggingEvent(
              Logger.class.getName(),
              LOGGER,
              Level.WARN,
              "Failed to handle update {}",
              new IllegalStateException("Error 2"),
              new Object[] {11L}));

      verify(gateway, times(1)).sendMessage(anyString());
    }

    @Test
    void should_evictOldestTrackedAlertOnlyWhenCacheExceedsCapacity_whenManyAlertsAreLogged() {
      for (int i = 0; i < 256; i++) {
        sut.doAppend(
            new LoggingEvent(Logger.class.getName(), LOGGER, Level.WARN, "Alert " + i, null, null));
      }

      sut.doAppend(
          new LoggingEvent(Logger.class.getName(), LOGGER, Level.WARN, "Alert 0", null, null));
      verify(gateway, times(1)).sendMessage("[WARN] org.sanmibuh.tedee.SampleLogger - Alert 0");

      sut.doAppend(
          new LoggingEvent(Logger.class.getName(), LOGGER, Level.WARN, "Alert 256", null, null));
      sut.doAppend(
          new LoggingEvent(Logger.class.getName(), LOGGER, Level.WARN, "Alert 1", null, null));

      verify(gateway, times(2)).sendMessage("[WARN] org.sanmibuh.tedee.SampleLogger - Alert 1");
    }

    @Test
    void should_swallowException_whenGatewayFailsToSendMessage() {
      willThrow(new RuntimeException("Telegram unreachable"))
          .given(gateway)
          .sendMessage(anyString());
      final var event =
          new LoggingEvent(Logger.class.getName(), LOGGER, Level.ERROR, "Fatal error", null, null);

      thenCode(() -> sut.append(event)).doesNotThrowAnyException();
    }

    @Test
    @SneakyThrows
    void should_ignoreReentrantLogEventAndSendSubsequentEvent_whenGatewayLogsDuringSend() {
      final var firstProcessed = new CountDownLatch(1);
      willAnswer(
              _ -> {
                LOGGER.error("Recursive error during HTTP call");
                sut.append(
                    new LoggingEvent(
                        Logger.class.getName(),
                        LOGGER,
                        Level.ERROR,
                        "Direct recursive error",
                        null,
                        null));
                firstProcessed.countDown();
                return null;
              })
          .given(gateway)
          .sendMessage("[WARN] org.sanmibuh.tedee.SampleLogger - First warning");

      LOGGER.warn("First warning");
      then(firstProcessed.await(5, TimeUnit.SECONDS)).isTrue();
      LOGGER.warn("Second warning");
      sut.stop();

      verify(gateway, times(1))
          .sendMessage("[WARN] org.sanmibuh.tedee.SampleLogger - First warning");
      verify(gateway, times(1))
          .sendMessage("[WARN] org.sanmibuh.tedee.SampleLogger - Second warning");
      verify(gateway, times(2)).sendMessage(anyString());
    }
  }

  @Nested
  class Lifecycle {

    @Test
    void
        should_attachNonBlockingAsyncAppenderToRootLoggerOnStartAndDetachOnStop_whenLifecycleTransitions() {
      softly.then(sut.isRunning()).isTrue();
      softly.then(sut.getContext()).isSameAs(ROOT_LOGGER.getLoggerContext());
      final var attached =
          java.util.stream.StreamSupport.stream(
                  java.util.Spliterators.spliteratorUnknownSize(
                      ROOT_LOGGER.iteratorForAppenders(), 0),
                  false)
              .filter(AsyncAppender.class::isInstance)
              .map(AsyncAppender.class::cast)
              .filter(async -> async.isAttached(sut))
              .findFirst();
      softly.then(attached).isPresent();
      attached.ifPresent(async -> {
        softly.then(async.isStarted()).isTrue();
        softly.then(async.isNeverBlock()).isTrue();
        softly.then(async.getContext()).isSameAs(ROOT_LOGGER.getLoggerContext());
      });

      sut.stop();

      softly.then(sut.isRunning()).isFalse();
      attached.ifPresent(async -> {
        softly.then(async.isStarted()).isFalse();
        softly.then(ROOT_LOGGER.isAttached(async)).isFalse();
      });

      sut.start();
      LOGGER.warn("Warning after restart");
      sut.stop();

      verify(gateway).sendMessage("[WARN] org.sanmibuh.tedee.SampleLogger - Warning after restart");
    }
  }
}
