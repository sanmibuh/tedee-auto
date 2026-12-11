package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.SneakyThrows;
import nl.altindag.log.LogCaptor;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.InlineButton;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class TelegramMessageDispatcherTest {

  @Mock private TelegramGateway gateway;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private TelegramMessageDispatcher sut;

  @BeforeEach
  void setUp() {
    sut = new TelegramMessageDispatcher(gateway);
    sut.start();
  }

  @AfterEach
  void tearDown() {
    sut.stop();
  }

  @Test
  @SneakyThrows
  void
      should_deliverOutboundMessagesInFifoOrderOnVirtualThreadWithoutBlockingCaller_whenEnqueued() {
    final var firstStarted = new CountDownLatch(1);
    final var releaseFirst = new CountDownLatch(1);
    final var thirdDelivered = new CountDownLatch(1);
    final var virtualThread = new AtomicBoolean();
    final var keyboard = List.of(List.of(new InlineButton("Front door", "lock:42")));

    willAnswer(
            _ -> {
              virtualThread.set(Thread.currentThread().isVirtual());
              firstStarted.countDown();
              releaseFirst.await(200, TimeUnit.MILLISECONDS);
              return null;
            })
        .given(gateway)
        .notify("First notification");
    willAnswer(
            _ -> {
              thirdDelivered.countDown();
              return null;
            })
        .given(gateway)
        .sendMessage("Third menu", keyboard);

    sut.notify("First notification");
    softly.then(firstStarted.await(200, TimeUnit.MILLISECONDS)).isTrue();
    sut.sendMessage("Second admin alert");
    sut.sendMessage("Third menu", keyboard);
    releaseFirst.countDown();
    softly.then(thirdDelivered.await(200, TimeUnit.MILLISECONDS)).isTrue();

    softly.then(sut.isRunning()).isTrue();
    softly.then(virtualThread.get()).isTrue();
    final var order = inOrder(gateway);
    order.verify(gateway).notify("First notification");
    order.verify(gateway).sendMessage("Second admin alert");
    order.verify(gateway).sendMessage("Third menu", keyboard);
  }

  @Test
  @SneakyThrows
  void should_logWarningAndContinueDeliveringSubsequentMessages_whenDeliveryFails() {
    final var secondDelivered = new CountDownLatch(1);
    willAnswer(
            _ -> {
              throw new RuntimeException("Telegram unreachable");
            })
        .given(gateway)
        .notify("Failing notification");
    willAnswer(
            _ -> {
              secondDelivered.countDown();
              return null;
            })
        .given(gateway)
        .sendMessage("Recovered admin message");

    try (final var logCaptor = LogCaptor.forClass(TelegramMessageDispatcher.class)) {
      sut.notify("Failing notification");
      sut.sendMessage("Recovered admin message");

      softly.then(secondDelivered.await(200, TimeUnit.MILLISECONDS)).isTrue();
      softly
          .then(logCaptor.getWarnLogs())
          .anyMatch(log -> log.contains("Failed to deliver Telegram message"));
    }
  }

  @Test
  @SneakyThrows
  void should_drainPendingMessagesAndIgnoreNewOnes_whenStopped() {
    final var firstStarted = new CountDownLatch(1);
    final var releaseFirst = new CountDownLatch(1);
    willAnswer(
            _ -> {
              firstStarted.countDown();
              releaseFirst.await(200, TimeUnit.MILLISECONDS);
              return null;
            })
        .given(gateway)
        .notify("In-flight message");

    sut.notify("In-flight message");
    then(firstStarted.await(200, TimeUnit.MILLISECONDS)).isTrue();
    sut.sendMessage("Queued before stop");
    final var stopThread = Thread.ofVirtual().start(() -> sut.stop());
    releaseFirst.countDown();
    stopThread.join(5000);
    sut.notify("Ignored after stop");

    softly.then(sut.isRunning()).isFalse();
    final var order = inOrder(gateway);
    order.verify(gateway).notify("In-flight message");
    order.verify(gateway).sendMessage("Queued before stop");
    verifyNoMoreInteractions(gateway);
  }
}
