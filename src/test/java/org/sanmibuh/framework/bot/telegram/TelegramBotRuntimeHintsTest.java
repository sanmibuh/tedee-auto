package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.framework.bot.telegram.TelegramClient.AnswerCallbackQueryRequest;
import org.sanmibuh.framework.bot.telegram.TelegramClient.CallbackQueryPayload;
import org.sanmibuh.framework.bot.telegram.TelegramClient.ChatPayload;
import org.sanmibuh.framework.bot.telegram.TelegramClient.GetMeResponse;
import org.sanmibuh.framework.bot.telegram.TelegramClient.InlineKeyboardMarkup;
import org.sanmibuh.framework.bot.telegram.TelegramClient.MessagePayload;
import org.sanmibuh.framework.bot.telegram.TelegramClient.SendMessageRequest;
import org.sanmibuh.framework.bot.telegram.TelegramClient.SetMyCommandsRequest;
import org.sanmibuh.framework.bot.telegram.TelegramClient.UpdatePayload;
import org.sanmibuh.framework.bot.telegram.TelegramClient.UpdatesResponse;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.BotCommand;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.BotProfile;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.InlineButton;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

class TelegramBotRuntimeHintsTest {

  private final TelegramBotRuntimeHints sut = new TelegramBotRuntimeHints();

  @ParameterizedTest
  @ValueSource(
      classes = {
        UpdatesResponse.class,
        UpdatePayload.class,
        MessagePayload.class,
        CallbackQueryPayload.class,
        ChatPayload.class,
        SendMessageRequest.class,
        InlineKeyboardMarkup.class,
        InlineButton.class,
        AnswerCallbackQueryRequest.class,
        SetMyCommandsRequest.class,
        BotCommand.class,
        GetMeResponse.class,
        BotProfile.class
      })
  void should_registerTelegramBotPayloadsForBinding_whenCalled(final Class<?> type) {
    final var hints = new RuntimeHints();

    sut.registerHints(hints, getClass().getClassLoader());

    then(RuntimeHintsPredicates.reflection()
            .onConstructorInvocation(type.getDeclaredConstructors()[0])
            .test(hints))
        .isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      classes = {
        TelegramBotProperties.class,
        TelegramLoggingProperties.class,
        DisconnectionProperties.class
      })
  void should_registerTelegramBotPropertiesForValidation_whenCalled(final Class<?> type) {
    final var hints = new RuntimeHints();

    sut.registerHints(hints, getClass().getClassLoader());

    then(RuntimeHintsPredicates.reflection()
            .onType(type)
            .withMemberCategories(
                MemberCategory.ACCESS_DECLARED_FIELDS, MemberCategory.INVOKE_DECLARED_METHODS)
            .test(hints))
        .isTrue();
  }
}
