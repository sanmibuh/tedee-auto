package org.sanmibuh.framework.bot.telegram;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

@RequiredArgsConstructor
public final class TelegramLogAppender extends AppenderBase<ILoggingEvent>
    implements SmartLifecycle {

  private final TelegramBotGateway gateway;
  private final TelegramLoggingProperties properties;
  private final Clock clock;
  private final Map<String, Instant> nextAllowedAt = new ConcurrentHashMap<>();
  private final ThreadLocal<Boolean> sending = ThreadLocal.withInitial(() -> false);

  @Override
  public void start() {
    final var rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    setContext(rootLogger.getLoggerContext());
    super.start();
    rootLogger.addAppender(this);
  }

  @Override
  public void stop() {
    final var rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    rootLogger.detachAppender(this);
    super.stop();
  }

  @Override
  public boolean isRunning() {
    return isStarted();
  }

  @Override
  protected void append(final ILoggingEvent event) {
    if (sending.get()
        || !event.getLevel().isGreaterOrEqual(Level.toLevel(properties.minLevel().name()))) {
      return;
    }
    final var message = format(event);
    if (!tryAcquire(message)) {
      return;
    }
    sending.set(true);
    try {
      gateway.sendMessage(message);
    } catch (final RuntimeException _) {
      // No-op
    } finally {
      sending.remove();
    }
  }

  private boolean tryAcquire(final String message) {
    final var now = clock.instant();
    final var acquired = new AtomicBoolean();
    nextAllowedAt.compute(
        message,
        (_, allowedAt) -> {
          if (allowedAt != null && now.isBefore(allowedAt)) {
            return allowedAt;
          }
          acquired.set(true);
          return now.plus(properties.cooldown());
        });
    return acquired.get();
  }

  private String format(final ILoggingEvent event) {
    final var header =
        "[%s] %s - %s"
            .formatted(event.getLevel(), event.getLoggerName(), event.getFormattedMessage());
    return Optional.ofNullable(event.getThrowableProxy())
        .map(throwable ->
            "%s%n%s: %s".formatted(header, throwable.getClassName(), throwable.getMessage()))
        .orElse(header);
  }
}
