package org.sanmibuh.framework.health;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramCommand;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;

@RequiredArgsConstructor
public final class HealthTelegramCommand implements TelegramCommand {

  private static final String COMMAND = "health";

  private final HealthEndpoint healthEndpoint;
  private final LocalizedMessages messages;

  @Override
  public String command() {
    return COMMAND;
  }

  @Override
  public String description() {
    return messages.get("health.command.description");
  }

  @Override
  public CommandOutcome onCommand() {
    throw new UnsupportedOperationException();
  }
}
