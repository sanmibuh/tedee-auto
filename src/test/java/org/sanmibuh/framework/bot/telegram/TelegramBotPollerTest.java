package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

import java.util.List;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate.TextUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdates;

@ExtendWith(MockitoExtension.class)
class TelegramBotPollerTest {

  @Mock private TelegramBotGateway gateway;
  @Mock private TelegramBot bot;

  private TelegramBotPoller sut;

  @BeforeEach
  void setUp() {
    sut = new TelegramBotPoller(gateway, bot);
  }

  @Test
  void should_pollUpdatesAdvanceOffsetAndDelegateToBot_whenUpdatesAreReturned() {
    final var firstUpdate = new TextUpdate(10L, 123L, "/schedule");
    final var secondUpdate = new TextUpdate(11L, 123L, "/schedule");
    given(gateway.getUpdates(0L))
        .willReturn(new TelegramUpdates(12L, List.of(firstUpdate, secondUpdate)));
    given(gateway.getUpdates(12L)).willReturn(new TelegramUpdates(12L, List.of()));

    sut.poll();
    sut.poll();

    verify(bot).handle(firstUpdate);
    verify(bot).handle(secondUpdate);
    verify(gateway).getUpdates(12L);
  }

  @Test
  void should_logWarning_whenPollingUpdatesFailsWithIntegrationException() {
    given(gateway.getUpdates(0L)).willThrow(new StubIntegrationException("Telegram down"));

    try (final var logCaptor = LogCaptor.forClass(TelegramBotPoller.class)) {
      sut.poll();

      then(logCaptor.getWarnLogs()).singleElement(STRING).contains("Failed to poll Telegram");
    }
  }

  @Test
  void
      should_logWarningAdvanceOffsetAndProcessNextUpdate_whenHandlingUpdateFailsWithIntegrationException() {
    final var firstUpdate = new TextUpdate(10L, 123L, "/schedule");
    final var secondUpdate = new TextUpdate(11L, 123L, "/schedule");
    given(gateway.getUpdates(0L))
        .willReturn(new TelegramUpdates(12L, List.of(firstUpdate, secondUpdate)));
    given(gateway.getUpdates(12L)).willReturn(new TelegramUpdates(12L, List.of()));
    willThrow(new StubIntegrationException("Send failed")).given(bot).handle(firstUpdate);

    try (final var logCaptor = LogCaptor.forClass(TelegramBotPoller.class)) {
      sut.poll();
      sut.poll();

      verify(bot).handle(secondUpdate);
      verify(gateway).getUpdates(12L);
      then(logCaptor.getWarnLogs()).singleElement(STRING).contains("10");
    }
  }

  private static final class StubIntegrationException extends IntegrationException {

    private StubIntegrationException(final String message) {
      super(message);
    }
  }
}
