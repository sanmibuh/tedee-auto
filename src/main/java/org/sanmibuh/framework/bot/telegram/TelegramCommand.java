package org.sanmibuh.framework.bot.telegram;

import java.util.Optional;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;

public interface TelegramCommand {

  Optional<CommandOutcome> onCommand(String text);
}
