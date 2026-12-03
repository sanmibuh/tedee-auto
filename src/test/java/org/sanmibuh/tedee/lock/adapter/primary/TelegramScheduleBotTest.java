package org.sanmibuh.tedee.lock.adapter.primary;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.sanmibuh.tedee.NotificationTestSupport.applicationLocale;
import static org.sanmibuh.tedee.NotificationTestSupport.messages;

import java.util.List;
import java.util.Locale;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.CallbackQuery;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Chat;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.InlineButton;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Message;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Update;
import org.sanmibuh.tedee.lock.application.GetAllLocksQuery;
import org.sanmibuh.tedee.lock.projection.LockProjection;

@ExtendWith(MockitoExtension.class)
class TelegramScheduleBotTest {

  private static final long ADMIN_CHAT_ID = 123456L;
  private static final long UNAUTHORIZED_CHAT_ID = 999999L;

  @Mock private TelegramBotGateway gateway;
  @Mock private QueryBus queryBus;

  private TelegramScheduleBot sut;

  @BeforeEach
  void setUp() {
    final var properties =
        new TelegramProperties(
            "http://telegram.local", "bot-token", "-100123", String.valueOf(ADMIN_CHAT_ID));
    sut =
        new TelegramScheduleBot(
            gateway, properties, queryBus, messages(), applicationLocale(Locale.ENGLISH));
  }

  @Nested
  class Authorization {

    @Test
    void should_ignoreAndWarn_whenMessageComesFromUnauthorizedChat() {
      final var update =
          new Update(1L, new Message(new Chat(UNAUTHORIZED_CHAT_ID), "/schedule"), null);

      try (final var logCaptor = LogCaptor.forClass(TelegramScheduleBot.class)) {
        sut.handle(update);

        verifyNoInteractions(queryBus, gateway);
        then(logCaptor.getWarnLogs())
            .singleElement(STRING)
            .contains(String.valueOf(UNAUTHORIZED_CHAT_ID));
      }
    }

    @Test
    void should_ignoreAndWarn_whenCallbackQueryComesFromUnauthorizedChat() {
      final var callbackQuery =
          new CallbackQuery("cb-1", new Message(new Chat(UNAUTHORIZED_CHAT_ID), null), "lock:10");
      final var update = new Update(1L, null, callbackQuery);

      try (final var logCaptor = LogCaptor.forClass(TelegramScheduleBot.class)) {
        sut.handle(update);

        verifyNoInteractions(queryBus, gateway);
        then(logCaptor.getWarnLogs())
            .singleElement(STRING)
            .contains(String.valueOf(UNAUTHORIZED_CHAT_ID));
      }
    }

    @Test
    void should_ignoreUpdate_whenMessageAndCallbackQueryAreAbsent() {
      sut.handle(new Update(1L, null, null));

      verifyNoInteractions(queryBus, gateway);
    }

    @Test
    void should_ignoreUpdate_whenCallbackQueryHasNoMessage() {
      sut.handle(new Update(1L, null, new CallbackQuery("cb-1", null, "lock:10")));

      verifyNoInteractions(queryBus, gateway);
    }
  }

  @Nested
  class ScheduleCommand {

    @Test
    void should_sendInlineKeyboardWithPairedLocks_whenAdminSendsScheduleCommand() {
      given(queryBus.dispatch(new GetAllLocksQuery()))
          .willReturn(
              List.of(
                  new LockProjection(10, "Front door", List.of()),
                  new LockProjection(20, "Back door", List.of("0 0 22 * * *"))));

      sut.handle(new Update(1L, new Message(new Chat(ADMIN_CHAT_ID), "/schedule"), null));

      verify(gateway)
          .sendMessage(
              "Select a lock:",
              List.of(
                  List.of(new InlineButton("Front door", "lock:10")),
                  List.of(new InlineButton("Back door", "lock:20"))));
    }

    @Test
    void should_sendEmptyLocksMessage_whenNoLocksArePaired() {
      given(queryBus.dispatch(new GetAllLocksQuery())).willReturn(List.of());

      sut.handle(new Update(1L, new Message(new Chat(ADMIN_CHAT_ID), "/schedule"), null));

      verify(gateway).sendMessage("No paired locks found.");
    }

    @Test
    void should_ignoreMessage_whenTextIsUnknownAndNoPromptIsPending() {
      sut.handle(new Update(1L, new Message(new Chat(ADMIN_CHAT_ID), "hello"), null));

      verifyNoInteractions(queryBus, gateway);
    }

    @Test
    void should_ignoreMessage_whenTextIsNull() {
      sut.handle(new Update(1L, new Message(new Chat(ADMIN_CHAT_ID), null), null));

      verifyNoInteractions(queryBus, gateway);
    }
  }
}
