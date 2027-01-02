package org.sanmibuh.ddd.adapter.outbox;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;

@Slf4j
final class OutboxWorker implements AutoCloseable {

  private final OutboxEventStore store;
  private final OutboxDispatcher dispatcher;
  private final Clock clock;
  private final int batchSize;
  private final Duration shutdownTimeout;
  private final ExecutorService executor;
  private final ExecutorService selector =
      Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());
  private final AtomicBoolean selectionPending = new AtomicBoolean();
  private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

  OutboxWorker(
      final OutboxEventStore store,
      final OutboxDispatcher dispatcher,
      final Clock clock,
      final int batchSize,
      final int concurrency,
      final Duration shutdownTimeout) {
    this.store = store;
    this.dispatcher = dispatcher;
    this.clock = clock;
    this.batchSize = batchSize;
    this.shutdownTimeout = shutdownTimeout;
    executor =
        new ThreadPoolExecutor(
            concurrency,
            concurrency,
            0,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(batchSize),
            Thread.ofVirtual().factory());
  }

  private static String keyOf(final PendingEvent candidate) {
    return candidate.aggregateType() + "/" + candidate.aggregateId();
  }

  private static void drain(final ExecutorService service, final long deadline) {
    service.shutdown();
    try {
      if (!service.awaitTermination(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
        service.shutdownNow();
      }
    } catch (final InterruptedException _) {
      service.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  void trigger() {
    if (selectionPending.compareAndSet(false, true)) {
      selector.execute(this::selectSafely);
    }
  }

  void processBatch() {
    submitBatch().forEach(CompletableFuture::join);
  }

  @Override
  public void close() {
    final var deadline = System.nanoTime() + shutdownTimeout.toNanos();
    drain(selector, deadline);
    drain(executor, deadline);
  }

  private void selectSafely() {
    selectionPending.set(false);
    try {
      submitBatch();
    } catch (final RuntimeException failure) {
      log.error("Outbox candidate selection failed", failure);
    }
  }

  private List<CompletableFuture<Void>> submitBatch() {
    return store.findDispatchable(clock.instant(), batchSize).stream()
        .filter(candidate -> inFlight.add(keyOf(candidate)))
        .map(this::submit)
        .takeWhile(Optional::isPresent)
        .map(Optional::get)
        .toList();
  }

  private Optional<CompletableFuture<Void>> submit(final PendingEvent candidate) {
    try {
      return Optional.of(
          CompletableFuture.runAsync(() -> dispatchSafely(candidate), executor)
              .exceptionally(failure ->
                  logError(candidate, Objects.requireNonNullElse(failure.getCause(), failure))));
    } catch (final RejectedExecutionException rejected) {
      inFlight.remove(keyOf(candidate));
      if (executor.isShutdown()) {
        throw rejected;
      }
      return Optional.empty();
    }
  }

  private Void logError(final PendingEvent candidate, final Throwable error) {
    log.error(
        "Outbox dispatch of aggregate {} {} failed with an error",
        candidate.aggregateType(),
        candidate.aggregateId(),
        error);
    return null;
  }

  private void dispatchSafely(final PendingEvent candidate) {
    try {
      drain(candidate);
    } catch (final RuntimeException failure) {
      log.error(
          "Outbox dispatch of aggregate {} {} failed unexpectedly",
          candidate.aggregateType(),
          candidate.aggregateId(),
          failure);
    } finally {
      inFlight.remove(keyOf(candidate));
    }
  }

  private void drain(final PendingEvent candidate) {
    var head = findHead(candidate);
    for (var processed = 0; processed < batchSize && head.isPresent(); processed++) {
      final var current = head.get();
      dispatcher.dispatch(current);
      head = findHead(candidate).filter(next -> !next.id().equals(current.id()));
    }
  }

  private Optional<PendingEvent> findHead(final PendingEvent candidate) {
    return store.findHead(candidate.aggregateType(), candidate.aggregateId(), clock.instant());
  }
}
