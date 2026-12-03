package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.InlineButton;

public sealed interface TelegramBotOutcome {

  sealed interface CommandOutcome extends TelegramBotOutcome permits Reply, Menu, Execute {}

  sealed interface CallbackOutcome extends TelegramBotOutcome permits Menu, Execute, AwaitInput {}

  record Reply(String text) implements CommandOutcome {}

  record Menu(String text, List<List<InlineButton>> keyboard)
      implements CommandOutcome, CallbackOutcome {}

  record Execute(Command command, String confirmationText)
      implements CommandOutcome, CallbackOutcome {}

  record AwaitInput(
      String promptText,
      Function<String, Command> commandBuilder,
      UnaryOperator<String> confirmationText,
      UnaryOperator<String> invalidText)
      implements CallbackOutcome {}
}
