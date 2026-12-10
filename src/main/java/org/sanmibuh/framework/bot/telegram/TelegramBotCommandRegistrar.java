package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.BotCommand;
import org.springframework.beans.factory.SmartInitializingSingleton;

@Slf4j
@RequiredArgsConstructor
public final class TelegramBotCommandRegistrar implements SmartInitializingSingleton {

  private final TelegramBotGateway gateway;
  private final List<TelegramCommand> commands;

  @Override
  public void afterSingletonsInstantiated() {
    if (commands.isEmpty()) {
      return;
    }
    final var botCommands =
        commands.stream()
            .map(command -> new BotCommand(command.command(), command.description()))
            .toList();
    try {
      gateway.setMyCommands(botCommands);
    } catch (final IntegrationException exception) {
      log.warn("Failed to register Telegram bot commands", exception);
    }
  }
}
