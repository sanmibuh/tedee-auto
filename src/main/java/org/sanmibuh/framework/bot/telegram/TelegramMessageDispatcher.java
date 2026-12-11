package org.sanmibuh.framework.bot.telegram;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.BooleanSupplier;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.InlineButton;
import org.sanmibuh.framework.notifier.Notifier;
import org.springframework.context.SmartLifecycle;

@Slf4j
public final class TelegramMessageDispatcher implements Notifier, SmartLifecycle {

  private static final int DEFAULT_QUEUE_CAPACITY = 1024;
  private static final Duration DEFAULT_DRAIN_TIMEOUT = Duration.ofSeconds(5);
  private static final OutboundMessage POISON_PILL = _ -> {};

  private final TelegramGateway gateway;
  private final int queueCapacity;
  private final Duration drainTimeout;
  private BlockingQueue<OutboundMessage> queue = new LinkedBlockingQueue<>();
  private @Nullable Thread worker;
  private boolean accepting = true;
  private boolean running;

  public TelegramMessageDispatcher(final TelegramGateway gateway) {
    this(gateway, DEFAULT_QUEUE_CAPACITY, DEFAULT_DRAIN_TIMEOUT);
  }

  TelegramMessageDispatcher(
      final TelegramGateway gateway, final int queueCapacity, final Duration drainTimeout) {
    this.gateway = gateway;
    this.queueCapacity = queueCapacity;
    this.drainTimeout = drainTimeout;
  }

  @Override
  public void notify(final String message) {
    var _ = enqueue(telegram -> telegram.notify(message), TelegramMessageDispatcher::noOp);
  }

  public void sendMessage(final String text) {
    var _ = enqueue(telegram -> telegram.sendMessage(text), TelegramMessageDispatcher::noOp);
  }

  boolean sendMessage(
      final String text, final Runnable onDeliverySuccess, final Runnable onDeliveryFailure) {
    return enqueue(
        telegram -> {
          telegram.sendMessage(text);
          onDeliverySuccess.run();
        },
        onDeliveryFailure);
  }

  void sendMessageIf(final String text, final BooleanSupplier condition) {
    var _ =
        enqueue(
            telegram -> {
              if (condition.getAsBoolean()) {
                telegram.sendMessage(text);
              }
            },
            TelegramMessageDispatcher::noOp);
  }

  public void sendMessage(final String text, final List<List<InlineButton>> inlineKeyboard) {
    var _ =
        enqueue(
            telegram -> telegram.sendMessage(text, inlineKeyboard),
            TelegramMessageDispatcher::noOp);
  }

  private synchronized boolean enqueue(
      final OutboundMessage message, final Runnable onDeliveryFailure) {
    if (!accepting) {
      return false;
    }
    if (queue.size() >= queueCapacity) {
      log.warn("Telegram outbound message queue is full; dropping message");
      return false;
    }
    queue.add(telegram -> {
      try {
        message.deliver(telegram);
      } catch (final RuntimeException exception) {
        log.warn("Failed to deliver Telegram message", exception);
        onDeliveryFailure.run();
      }
    });
    return true;
  }

  private static void noOp() {
    // No-op
  }

  @Override
  public synchronized void start() {
    if (running || isWorkerAlive()) {
      return;
    }
    if (!accepting) {
      queue = new LinkedBlockingQueue<>();
      accepting = true;
    }
    running = true;
    final var activeQueue = queue;
    worker = Thread.ofVirtual().start(() -> processQueue(activeQueue));
  }

  private boolean isWorkerAlive() {
    return worker != null && worker.isAlive();
  }

  @Override
  public void stop() {
    awaitWorkerPITEquivalent(beginStop());
  }

  @Override
  public void stop(final Runnable callback) {
    final var currentWorker = beginStop();
    Thread.ofVirtual()
        .start(() -> {
          try {
            awaitWorkerPITEquivalent(currentWorker);
          } finally {
            callback.run();
          }
        });
  }

  private synchronized @Nullable Thread beginStop() {
    if (running) {
      accepting = false;
      running = false;
      queue.add(POISON_PILL);
    }
    return worker;
  }

  private void awaitWorkerPITEquivalent(final @Nullable Thread currentWorker) {
    if (currentWorker == null) {
      return;
    }
    try {
      if (!currentWorker.join(drainTimeout)) {
        currentWorker.interrupt();
      }
    } catch (final InterruptedException _) {
      currentWorker.interrupt();
      Thread.currentThread().interrupt();
    }
  }

  @Override
  public synchronized boolean isRunning() {
    return running;
  }

  @Override
  public int getPhase() {
    return 0;
  }

  private void processQueue(final BlockingQueue<OutboundMessage> activeQueue) {
    while (true) {
      final var message = takePITEquivalent(activeQueue);
      if (message.isEmpty() || message.get() == POISON_PILL) {
        return;
      }
      message.get().deliver(gateway);
    }
  }

  private Optional<OutboundMessage> takePITEquivalent(
      final BlockingQueue<OutboundMessage> activeQueue) {
    try {
      return Optional.of(activeQueue.take());
    } catch (final InterruptedException _) {
      Thread.currentThread().interrupt();
      return Optional.empty();
    }
  }

  @FunctionalInterface
  private interface OutboundMessage {

    void deliver(TelegramGateway gateway);
  }
}
