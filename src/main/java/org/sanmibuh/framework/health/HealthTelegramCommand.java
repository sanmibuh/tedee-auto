package org.sanmibuh.framework.health;

import java.util.Map;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.bot.telegram.TelegramCommand;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.health.actuate.endpoint.CompositeHealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;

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
  @SuppressWarnings("NullAway")
  public CommandOutcome onCommand() {
    final var readiness = (CompositeHealthDescriptor) healthEndpoint.healthForPath(READINESS_GROUP);
    final var components = readiness.getComponents();
    final var summary =
        Stream.of(
                messages.get("health.summary." + statusKey(readiness.getStatus())),
                renderComponent(components, "db", "health.db."),
                renderComponent(components, "tedeeBridge", "health.bridge."),
                renderComponent(components, "telegram", "health.telegram."))
            .reduce((first, second) -> first + "\n" + second)
            .orElseThrow();
    return new Reply(summary);
  }

  @SuppressWarnings("NullAway")
  private String renderComponent(
      final Map<String, HealthDescriptor> components,
      final String componentName,
      final String messagePrefix) {
    return messages.get(messagePrefix + statusKey(components.get(componentName).getStatus()));
  }

  private static String statusKey(final Status status) {
    if (Status.UP.equals(status)) {
      return "up";
    }
    if (Status.OUT_OF_SERVICE.equals(status)) {
      return "out_of_service";
    }
    return "down";
  }
}
