package org.sanmibuh.tedee.lock.adapter.primary;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotClient.AnswerCallbackQueryRequest;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotClient.InlineKeyboardMarkup;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotClient.SendMessageRequest;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotClient.UpdatesResponse;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.CallbackQuery;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Chat;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.InlineButton;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Message;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Update;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

class TelegramBotRuntimeHintsTest {

  private final TelegramBotRuntimeHints sut = new TelegramBotRuntimeHints();

  @ParameterizedTest
  @ValueSource(
      classes = {
        UpdatesResponse.class,
        Update.class,
        Message.class,
        CallbackQuery.class,
        Chat.class,
        SendMessageRequest.class,
        InlineKeyboardMarkup.class,
        InlineButton.class,
        AnswerCallbackQueryRequest.class
      })
  void should_registerTelegramBotPayloadsForBinding_whenCalled(final Class<?> type) {
    final var hints = new RuntimeHints();

    sut.registerHints(hints, getClass().getClassLoader());

    then(RuntimeHintsPredicates.reflection()
            .onConstructorInvocation(type.getDeclaredConstructors()[0])
            .test(hints))
        .isTrue();
  }

  @Test
  void should_registerTelegramBotPropertiesForValidation_whenCalled() {
    final var hints = new RuntimeHints();

    sut.registerHints(hints, getClass().getClassLoader());

    then(RuntimeHintsPredicates.reflection()
            .onType(TelegramBotProperties.class)
            .withMemberCategories(
                MemberCategory.ACCESS_DECLARED_FIELDS, MemberCategory.INVOKE_DECLARED_METHODS)
            .test(hints))
        .isTrue();
  }
}
