package org.sanmibuh.framework.health;

import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.bot.telegram.TelegramCommand;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;

@RequiredArgsConstructor
public final class HealthTelegramCommand implements TelegramCommand {

  private static final String COMMAND = "health";
  private static final String READINESS_GROUP = "readiness";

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
    healthEndpoint.healthForPath(READINESS_GROUP);
    final var summary =
        Stream.of(
                messages.get("health.summary.up"),
                messages.get("health.db.up"),
                messages.get("health.bridge.up"),
                messages.get("health.telegram.up"))
            .reduce((first, second) -> first + "\n" + second)
            .orElseThrow();
    return new Reply(summary);
  }
}
