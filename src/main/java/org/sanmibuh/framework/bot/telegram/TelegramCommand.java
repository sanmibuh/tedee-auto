package org.sanmibuh.framework.bot.telegram;

import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;

public interface TelegramCommand {

  String command();

  String description();

  CommandOutcome onCommand();
}
