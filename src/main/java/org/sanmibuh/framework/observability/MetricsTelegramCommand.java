package org.sanmibuh.framework.observability;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.bot.telegram.TelegramCommand;
import org.sanmibuh.framework.i18n.LocalizedMessages;

@RequiredArgsConstructor
final class MetricsTelegramCommand implements TelegramCommand {

  private final MeterRegistry registry;
  private final LocalizedMessages messages;

  @Override
  public String command() {
    throw new UnsupportedOperationException();
  }

  @Override
  public String description() {
    throw new UnsupportedOperationException();
  }

  @Override
  public CommandOutcome onCommand() {
    return new Reply(messages.get("metrics.summary.empty"));
  }
}
