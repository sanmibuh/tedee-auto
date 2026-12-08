package org.sanmibuh.framework.bot.telegram;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import java.time.Clock;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class TelegramLogAppender extends AppenderBase<ILoggingEvent> {

  private final TelegramBotGateway gateway;
  private final TelegramLoggingProperties properties;
  private final Clock clock;

  @Override
  protected void append(final ILoggingEvent event) {
    if (!event.getLevel().isGreaterOrEqual(Level.toLevel(properties.minLevel().name()))) {
      return;
    }
    gateway.sendMessage(format(event));
  }

  private String format(final ILoggingEvent event) {
    final var header =
        "[%s] %s - %s"
            .formatted(event.getLevel(), event.getLoggerName(), event.getFormattedMessage());
    final var throwable = event.getThrowableProxy();
    if (throwable == null) {
      return header;
    }
    return header + "\n" + throwable.getClassName() + ": " + throwable.getMessage();
  }
}
