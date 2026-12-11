package org.sanmibuh.framework.bot.telegram;

import org.jspecify.annotations.Nullable;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.AnswerCallbackQueryRequest;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.GetMeResponse;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.SendMessageRequest;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.SetMyCommandsRequest;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.UpdatesResponse;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.BotCommand;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.InlineButton;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;

final class TelegramBotRuntimeHints implements RuntimeHintsRegistrar {

  private final BindingReflectionHintsRegistrar bindingRegistrar =
      new BindingReflectionHintsRegistrar();

  @Override
  public void registerHints(final RuntimeHints hints, final @Nullable ClassLoader classLoader) {
    bindingRegistrar.registerReflectionHints(
        hints.reflection(),
        UpdatesResponse.class,
        SendMessageRequest.class,
        InlineButton.class,
        AnswerCallbackQueryRequest.class,
        SetMyCommandsRequest.class,
        BotCommand.class,
        GetMeResponse.class);
    hints
        .reflection()
        .registerType(
            TelegramBotProperties.class,
            MemberCategory.ACCESS_DECLARED_FIELDS,
            MemberCategory.INVOKE_DECLARED_METHODS)
        .registerType(
            TelegramLoggingProperties.class,
            MemberCategory.ACCESS_DECLARED_FIELDS,
            MemberCategory.INVOKE_DECLARED_METHODS)
        .registerType(
            DisconnectionProperties.class,
            MemberCategory.ACCESS_DECLARED_FIELDS,
            MemberCategory.INVOKE_DECLARED_METHODS);
  }
}
