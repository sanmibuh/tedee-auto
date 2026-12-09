package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.SmartInitializingSingleton;

@RequiredArgsConstructor
public final class TelegramBotCommandRegistrar implements SmartInitializingSingleton {

  @SuppressWarnings("UnusedVariable")
  private final TelegramBotGateway gateway;

  @SuppressWarnings("UnusedVariable")
  private final List<TelegramCommand> commands;

  @Override
  public void afterSingletonsInstantiated() {
    // No-op
  }
}
