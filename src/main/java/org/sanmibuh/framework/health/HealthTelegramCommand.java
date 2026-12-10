package org.sanmibuh.framework.health;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramCommand;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;

@RequiredArgsConstructor
public final class HealthTelegramCommand implements TelegramCommand {

  private final HealthEndpoint healthEndpoint;
  private final LocalizedMessages messages;

  @Override
  public String command() {
    return "";
  }

  @Override
  public String description() {
    return "";
  }

  @Override
  public CommandOutcome onCommand() {
    throw new UnsupportedOperationException();
  }
}
