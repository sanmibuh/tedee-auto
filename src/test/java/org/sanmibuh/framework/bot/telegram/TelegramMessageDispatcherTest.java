package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Duration;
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

  @Test
  void should_deliverMessagesQueuedBeforeInitialStart_whenStartedLater() {
    final var unstartedDispatcher = new TelegramMessageDispatcher(gateway);

    unstartedDispatcher.notify("Queued before start");
    unstartedDispatcher.start();
    unstartedDispatcher.stop();

    verify(gateway).notify("Queued before start");
  }

  @Test
  void should_ignoreRepeatedStartAndStopCallsAndDeliverAfterRestart_whenLifecycleRepeats() {
    sut.start();
    sut.stop();
    sut.stop();
    sut.start();
    sut.notify("Message after restart");
    sut.stop();

    softly.then(sut.isRunning()).isFalse();
    verify(gateway).notify("Message after restart");
  }

  @Test
  @SneakyThrows
  void should_notLaunchSecondWorker_whenStartIsCalledWhilePreviousWorkerOutlivesStopTimeout() {
    final var shortTimeoutDispatcher =
        new TelegramMessageDispatcher(gateway, 10, Duration.ofMillis(20));
    shortTimeoutDispatcher.start();
    final var firstStarted = new CountDownLatch(1);
    final var releaseFirst = new CountDownLatch(1);
    willAnswer(
            _ -> {
              firstStarted.countDown();
              try {
                releaseFirst.await(200, TimeUnit.MILLISECONDS);
              } catch (final InterruptedException _) {
                releaseFirst.await(200, TimeUnit.MILLISECONDS);
              }
              return null;
            })
        .given(gateway)
        .notify("Slow message");

    shortTimeoutDispatcher.notify("Slow message");
    softly.then(firstStarted.await(200, TimeUnit.MILLISECONDS)).isTrue();
    shortTimeoutDispatcher.stop();
    shortTimeoutDispatcher.start();

    softly.then(shortTimeoutDispatcher.isRunning()).isFalse();
    releaseFirst.countDown();
  }

  @Test
  @SneakyThrows
  void should_dropMessageAndLogWarningWithoutBlocking_whenQueueCapacityIsExceeded() {
    final var boundedDispatcher = new TelegramMessageDispatcher(gateway, 1, Duration.ofSeconds(1));
    boundedDispatcher.start();
    final var firstStarted = new CountDownLatch(1);
    final var releaseFirst = new CountDownLatch(1);
    willAnswer(
            _ -> {
              firstStarted.countDown();
              releaseFirst.await(200, TimeUnit.MILLISECONDS);
              return null;
            })
        .given(gateway)
        .notify("In-flight");

    try (final var logCaptor = LogCaptor.forClass(TelegramMessageDispatcher.class)) {
      boundedDispatcher.notify("In-flight");
      softly.then(firstStarted.await(200, TimeUnit.MILLISECONDS)).isTrue();
      boundedDispatcher.notify("Queued in single slot");
      boundedDispatcher.notify("Dropped overflow");
      releaseFirst.countDown();
      boundedDispatcher.stop();

      softly
          .then(logCaptor.getWarnLogs())
          .anyMatch(log -> log.contains("Telegram outbound message queue is full"));
    }

    final var order = inOrder(gateway);
    order.verify(gateway).notify("In-flight");
    order.verify(gateway).notify("Queued in single slot");
    verifyNoMoreInteractions(gateway);
  }

  @Test
  @SneakyThrows
  void should_returnBeforeDeliveryCompletes_whenStoppingWithCallback() {
    final var deliveryStarted = new CountDownLatch(1);
    final var releaseDelivery = new CountDownLatch(1);
    final var stopReturned = new CountDownLatch(1);
    final var callbackCalled = new CountDownLatch(1);
    willAnswer(
            _ -> {
              deliveryStarted.countDown();
              releaseDelivery.await(10, TimeUnit.SECONDS);
              return null;
            })
        .given(gateway)
        .notify("In-flight message");
    sut.notify("In-flight message");
    softly.then(deliveryStarted.await(5, TimeUnit.SECONDS)).isTrue();

    final var stopThread =
        Thread.ofVirtual()
            .start(() -> {
              sut.stop(callbackCalled::countDown);
              stopReturned.countDown();
            });
    try {
      softly.then(stopReturned.await(1, TimeUnit.SECONDS)).isTrue();
      softly.then(callbackCalled.getCount()).isEqualTo(1);
    } finally {
      releaseDelivery.countDown();
      stopThread.join(5000);
    }
    softly.then(callbackCalled.await(5, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  @SneakyThrows
  void should_interruptWorkerAndInvokeCallback_whenStopExceedsDrainTimeout() {
    final var shortTimeoutDispatcher =
        new TelegramMessageDispatcher(gateway, 10, Duration.ofMillis(20));
    shortTimeoutDispatcher.start();
    final var firstStarted = new CountDownLatch(1);
    final var neverReleased = new CountDownLatch(1);
    final var interrupted = new CountDownLatch(1);
    final var callbackCalled = new CountDownLatch(1);
    willAnswer(
            _ -> {
              firstStarted.countDown();
              try {
                neverReleased.await(200, TimeUnit.MILLISECONDS);
              } catch (final InterruptedException _) {
                interrupted.countDown();
              }
              return null;
            })
        .given(gateway)
        .notify("Blocked message");

    shortTimeoutDispatcher.notify("Blocked message");
    softly.then(firstStarted.await(200, TimeUnit.MILLISECONDS)).isTrue();
    shortTimeoutDispatcher.stop(callbackCalled::countDown);

    softly.then(interrupted.await(200, TimeUnit.MILLISECONDS)).isTrue();
    softly.then(callbackCalled.await(5, TimeUnit.SECONDS)).isTrue();
    softly.then(shortTimeoutDispatcher.isRunning()).isFalse();
  }
}
