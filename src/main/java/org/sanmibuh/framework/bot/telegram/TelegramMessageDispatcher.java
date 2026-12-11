package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.InlineButton;
import org.sanmibuh.framework.notifier.Notifier;
import org.springframework.context.SmartLifecycle;

@Slf4j
public final class TelegramMessageDispatcher implements Notifier, SmartLifecycle {

  private static final OutboundMessage POISON_PILL = _ -> {};

  private final TelegramGateway gateway;
  private final BlockingQueue<OutboundMessage> queue = new LinkedBlockingQueue<>();
  private @Nullable Thread worker;
  private boolean running;

  public TelegramMessageDispatcher(final TelegramGateway gateway) {
    this.gateway = gateway;
  }

  TelegramMessageDispatcher(
      final TelegramGateway gateway,
      final int queueCapacity,
      final java.time.Duration drainTimeout) {
    this.gateway = gateway;
  }

  @Override
  public void notify(final String message) {
    enqueue(telegram -> telegram.notify(message));
  }

  public void sendMessage(final String text) {
    enqueue(telegram -> telegram.sendMessage(text));
  }

  public void sendMessage(final String text, final List<List<InlineButton>> inlineKeyboard) {
    enqueue(telegram -> telegram.sendMessage(text, inlineKeyboard));
  }

  private synchronized void enqueue(final OutboundMessage message) {
    if (running) {
      queue.add(message);
    }
  }

  @Override
  public synchronized void start() {
    running = true;
    worker = Thread.ofVirtual().start(this::processQueue);
  }

  @Override
  public void stop() {
    final Thread currentWorker;
    synchronized (this) {
      running = false;
      queue.add(POISON_PILL);
      currentWorker = worker;
      worker = null;
    }
    joinPITEquivalent(currentWorker);
  }

  private void joinPITEquivalent(final @Nullable Thread currentWorker) {
    if (currentWorker == null) {
      return;
    }
    try {
      currentWorker.join();
    } catch (final InterruptedException _) {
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

  private void processQueue() {
    while (true) {
      final var message = takePITEquivalent();
      if (message == null || message == POISON_PILL) {
        return;
      }
      deliver(message);
    }
  }

  private @Nullable OutboundMessage takePITEquivalent() {
    try {
      return queue.take();
    } catch (final InterruptedException _) {
      Thread.currentThread().interrupt();
      return null;
    }
  }

  private void deliver(final OutboundMessage message) {
    try {
      message.deliver(gateway);
    } catch (final RuntimeException exception) {
      log.warn("Failed to deliver Telegram message", exception);
    }
  }

  @FunctionalInterface
  private interface OutboundMessage {

    void deliver(TelegramGateway gateway);
  }
}
