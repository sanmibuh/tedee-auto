package org.sanmibuh.framework.bot.telegram;

import ch.qos.logback.classic.AsyncAppender;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import ch.qos.logback.core.filter.Filter;
import ch.qos.logback.core.spi.FilterReply;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.LogLevel;
import org.springframework.context.SmartLifecycle;

public final class TelegramLogAppender extends AppenderBase<ILoggingEvent>
    implements SmartLifecycle {

  private static final int MAX_TRACKED_ALERTS = 256;

  private final TelegramLoggingProperties properties;
  private final Clock clock;

  public TelegramLogAppender(
      final TelegramMessageDispatcher dispatcher,
      final TelegramLoggingProperties properties,
      final Clock clock) {
    this.properties = properties;
    this.clock = clock;
  }

  private final Map<AlertKey, Instant> nextAllowedAt =
      new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<AlertKey, Instant> eldest) {
          return size() > MAX_TRACKED_ALERTS;
        }
      };
  private final ThreadLocal<Boolean> sending = ThreadLocal.withInitial(() -> false);
  private AsyncAppender asyncAppender = new AsyncAppender();

  @Override
  public void start() {
    final var rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    final var loggerContext = rootLogger.getLoggerContext();
    setContext(loggerContext);
    super.start();
    asyncAppender = new AsyncAppender();
    asyncAppender.setContext(loggerContext);
    asyncAppender.setNeverBlock(true);
    asyncAppender.addFilter(
        new Filter<>() {
          @Override
          public FilterReply decide(final ILoggingEvent event) {
            return sending.get() ? FilterReply.DENY : FilterReply.NEUTRAL;
          }
        });
    asyncAppender.addAppender(this);
    asyncAppender.start();
    rootLogger.addAppender(asyncAppender);
  }

  @Override
  public void stop() {
    final var rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    rootLogger.detachAppender(asyncAppender);
    asyncAppender.stop();
    asyncAppender.detachAppender(this);
    super.stop();
  }

  @Override
  public boolean isRunning() {
    return isStarted();
  }

  @Override
  protected void append(final ILoggingEvent event) {
    if (sending.get() || !event.getLevel().isGreaterOrEqual(toLogbackLevel())) {
      return;
    }
    if (!tryAcquire(event)) {
      return;
    }
    final var _ = format(event);
    sending.set(true);
    try {
      // No-op
    } finally {
      sending.remove();
    }
  }

  private Level toLogbackLevel() {
    final var minLevel = properties.minLevel();
    return minLevel == LogLevel.FATAL ? Level.ERROR : Level.toLevel(minLevel.name());
  }

  private synchronized boolean tryAcquire(final ILoggingEvent event) {
    final var now = clock.instant();
    nextAllowedAt.values().removeIf(allowedAt -> !now.isBefore(allowedAt));
    final var key = new AlertKey(event.getLevel(), event.getLoggerName(), event.getMessage());
    final var allowedAt = nextAllowedAt.get(key);
    if (allowedAt != null) {
      return false;
    }
    nextAllowedAt.put(key, now.plus(properties.cooldown()));
    return true;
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

  private record AlertKey(Level level, @Nullable String loggerName, @Nullable String template) {}
}
