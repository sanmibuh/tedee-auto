package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.AnswerCallbackQueryRequest;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.CallbackQueryPayload;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.ChatPayload;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.GetMeResponse;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.InlineKeyboardMarkup;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.MessagePayload;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.SendMessageRequest;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.SetMyCommandsRequest;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.UpdatePayload;
import org.sanmibuh.framework.bot.telegram.TelegramBotClient.UpdatesResponse;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.BotCommand;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.BotProfile;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.InlineButton;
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
