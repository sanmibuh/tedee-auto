package org.sanmibuh.ddd.adapter.outbox;

import static org.awaitility.Awaitility.await;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.domain.NoSubscribersRequired;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@RequiredArgsConstructor
final class OutboxTestHarness {

  static final Duration TIMEOUT = Duration.ofSeconds(20);

  private static final String AGGREGATE_TYPE = "StubAggregate";
  private static final int BATCH_SIZE = 10;
  private static final int CONCURRENCY = 4;

  private final OutboxEventStore store;
  private final JdbcTemplate jdbcTemplate;
  private final PlatformTransactionManager transactionManager;
  private final EventPayloadMapper payloadMapper =
      new EventPayloadMapper(JsonMapper.builder().build());
  private final List<Delivery> deliveries = new CopyOnWriteArrayList<>();
  private final List<String> aggregateIds = new ArrayList<>();

  String newAggregateId() {
    final var id = UUID.randomUUID().toString();
    aggregateIds.add(id);
    return id;
  }

  void publish(final String aggregateId, final int... sequences) {
    final var envelopes =
        IntStream.of(sequences)
            .mapToObj(sequence -> {
              final var event =
                  new StubEventOccurred(
                      new EventMetadata(UUID.randomUUID(), Instant.now(), "tester"),
                      UUID.fromString(aggregateId),
                      sequence);
              return new EventEnvelope(
                  event.metadata().eventId(),
                  EventTypeResolver.identifierOf(event),
                  payloadMapper.write(event));
            })
            .toList();
    append(aggregateId, envelopes.toArray(EventEnvelope[]::new));
  }

  private void append(final String aggregateId, final EventEnvelope... envelopes) {
    aggregateIds.add(aggregateId);
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(
            status -> store.append(AGGREGATE_TYPE, aggregateId, List.of(envelopes)));
  }

  void publishOptedOut(final String aggregateId) {
    final var event =
        new OptedOutOccurred(
            new EventMetadata(UUID.randomUUID(), Instant.now(), "tester"),
            UUID.fromString(aggregateId));
    append(
        aggregateId,
        new EventEnvelope(
            event.metadata().eventId(),
            EventTypeResolver.identifierOf(event),
            payloadMapper.write(event)));
  }

  void publishUnknownType(final String aggregateId) {
    append(aggregateId, new EventEnvelope(UUID.randomUUID(), "Stub.Unknown", "{}"));
  }

  int attemptCountOf(final String aggregateId) {
    return jdbcTemplate
        .queryForList(
            "SELECT attempt_count FROM outbox_pending WHERE aggregate_id = ? ORDER BY aggregate_position",
            Integer.class,
            aggregateId)
        .getFirst();
  }

  List<Integer> archivedAttemptCountsOf(final String aggregateId) {
    return jdbcTemplate.queryForList(
        "SELECT attempt_count FROM outbox_archive WHERE aggregate_id = ? ORDER BY aggregate_position",
        Integer.class,
        aggregateId);
  }

  int archivedWithLastAttemptCount(final String aggregateId) {
    return jdbcTemplate
        .queryForList(
            "SELECT COUNT(*) FROM outbox_archive WHERE aggregate_id = ? AND last_attempt_at IS NOT NULL",
            Integer.class,
            aggregateId)
        .getFirst();
  }

  Duration retryDelayOf(final String aggregateId) {
    return jdbcTemplate
        .queryForList(
            """
            SELECT DATEDIFF('MILLISECOND', last_attempt_at, next_attempt_at)
            FROM outbox_pending WHERE aggregate_id = ? ORDER BY aggregate_position
            """,
            Long.class,
            aggregateId)
        .stream()
        .map(Duration::ofMillis)
        .findFirst()
        .orElseThrow();
  }

  String lastErrorOf(final String aggregateId) {
    return jdbcTemplate
        .queryForList(
            "SELECT last_error FROM outbox_pending WHERE aggregate_id = ? ORDER BY aggregate_position",
            String.class,
            aggregateId)
        .getFirst();
  }

  RecordingHandler handler() {
    return handler(event -> {});
  }

  RecordingHandler handler(final Consumer<StubEventOccurred> hook) {
    return new RecordingHandler(deliveries, hook);
  }

  OutboxWorker newWorker(final DomainEventHandler<?>... handlers) {
    return newWorker(store, Duration.ofMinutes(1), Duration.ofMinutes(1), handlers);
  }

  OutboxWorker newWorker(
      final OutboxEventStore workerStore,
      final Duration retryDelay,
      final Duration lockLease,
      final DomainEventHandler<?>... handlers) {
    return newWorker(workerStore, new OutboxBackoff(retryDelay, retryDelay), lockLease, handlers);
  }

  OutboxWorker newWorker(
      final OutboxEventStore workerStore,
      final OutboxBackoff backoff,
      final Duration lockLease,
      final DomainEventHandler<?>... handlers) {
    final var clock = Clock.systemUTC();
    return new OutboxWorker(
        workerStore,
        new JdbcTemplateLockProvider(
            JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(jdbcTemplate)
                .withTableName("outbox_lock")
                .usingDbTime()
                .build()),
        newDispatcher(workerStore, backoff, handlers),
        clock,
        BATCH_SIZE,
        CONCURRENCY,
        lockLease);
  }

  OutboxDispatcher newDispatcher(
      final OutboxEventStore dispatcherStore,
      final OutboxBackoff backoff,
      final DomainEventHandler<?>... handlers) {
    final var beanFactory = new StaticListableBeanFactory();
    for (var index = 0; index < handlers.length; index++) {
      beanFactory.addBean("handler" + index, handlers[index]);
    }
    return new OutboxDispatcher(
        dispatcherStore,
        new EventTypeResolver(
            List.<Class<? extends DomainEvent<?>>>of(
                StubEventOccurred.class, OptedOutOccurred.class)),
        payloadMapper,
        new EventSubscriberResolver(beanFactory),
        new TransactionTemplate(transactionManager),
        Clock.systemUTC(),
        backoff);
  }

  void drainConcurrently(final List<String> ids, final List<OutboxWorker> workers) {
    try (final var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      workers.forEach(worker ->
          executor.execute(() ->
              await()
                  .atMost(TIMEOUT)
                  .until(() -> {
                    worker.processBatch();
                    return pendingCount(ids) == 0;
                  })));
    }
  }

  List<Integer> sequencesOf(final String aggregateId) {
    return deliveries.stream()
        .filter(delivery -> delivery.aggregateId().equals(aggregateId))
        .map(Delivery::sequence)
        .toList();
  }

  List<Delivery> deliveries() {
    return deliveries;
  }

  int pendingCount(final List<String> ids) {
    return count("outbox_pending", ids);
  }

  int archivedCount(final List<String> ids) {
    return count("outbox_archive", ids);
  }

  void cleanUp() {
    aggregateIds.forEach(id -> {
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE aggregate_id = ?", id);
      jdbcTemplate.update("DELETE FROM outbox_archive WHERE aggregate_id = ?", id);
      jdbcTemplate.update("DELETE FROM outbox_sequence WHERE aggregate_id = ?", id);
      jdbcTemplate.update("DELETE FROM outbox_lock WHERE name LIKE ?", "outbox-%-" + id);
    });
  }

  private int count(final String table, final List<String> ids) {
    final var placeholders = String.join(",", ids.stream().map(id -> "?").toList());
    return jdbcTemplate
        .queryForList(
            "SELECT COUNT(*) FROM %s WHERE aggregate_id IN (%s)".formatted(table, placeholders),
            Integer.class,
            ids.toArray())
        .getFirst();
  }

  interface StubEvent extends DomainEvent<UUID> {}

  record StubEventOccurred(EventMetadata metadata, UUID aggregateId, int sequence)
      implements StubEvent {}

  @NoSubscribersRequired
  record OptedOutOccurred(EventMetadata metadata, UUID aggregateId) implements StubEvent {}

  record Delivery(String aggregateId, int sequence, UUID eventId) {}

  record RecordingHandler(List<Delivery> deliveries, Consumer<StubEventOccurred> hook)
      implements DomainEventHandler<StubEventOccurred> {

    @Override
    public void handle(final StubEventOccurred event) {
      deliveries.add(
          new Delivery(
              event.aggregateId().toString(), event.sequence(), event.metadata().eventId()));
      hook.accept(event);
    }
  }
}
