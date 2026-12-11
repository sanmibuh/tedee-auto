package org.sanmibuh.framework.bot.telegram;

import static org.mockito.Mockito.verify;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class TelegramLifecycleNotifierTest {

  @Mock private TelegramGateway gateway;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private TelegramMessageDispatcher dispatcher;
  private TelegramLifecycleNotifier sut;

  @BeforeEach
  void setUp() {
    dispatcher = new TelegramMessageDispatcher(gateway);
    dispatcher.start();
    sut = new TelegramLifecycleNotifier(dispatcher, localizedMessages(Locale.ENGLISH));
  }

  @AfterEach
  void tearDown() {
    dispatcher.stop();
  }

  @Nested
  class Starting {

    @Test
    void should_enqueueStartupMessageAndMarkRunning_whenStarting() {
      sut.start();
      dispatcher.stop();

      softly.then(sut.isRunning()).isTrue();
      softly.then(sut.getPhase()).isGreaterThan(dispatcher.getPhase());
      verify(gateway).sendMessage("🟢 Application started");
    }
  }

  @Nested
  class Stopping {

    @Test
    void should_enqueueShutdownMessageBeforeDispatcherDrainsAndMarkStopped_whenStopping() {
      sut.start();

      sut.stop();
      dispatcher.stop();

      softly.then(sut.isRunning()).isFalse();
      verify(gateway).sendMessage("🟢 Application started");
      verify(gateway).sendMessage("🔴 Application shutting down");
    }
  }
}
