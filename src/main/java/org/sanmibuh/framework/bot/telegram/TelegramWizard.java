package org.sanmibuh.framework.bot.telegram;

import java.util.Optional;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CallbackOutcome;

public interface TelegramWizard extends TelegramCommand {

  Optional<CallbackOutcome> onCallback(String data);
}
