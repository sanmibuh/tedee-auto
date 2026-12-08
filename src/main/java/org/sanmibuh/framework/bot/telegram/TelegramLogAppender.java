package org.sanmibuh.framework.bot.telegram;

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
    gateway.sendMessage(
        "[%s] %s - %s"
            .formatted(event.getLevel(), event.getLoggerName(), event.getFormattedMessage()));
  }
}
