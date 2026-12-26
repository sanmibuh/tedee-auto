package org.sanmibuh.ddd.adapter.outbox;

import static org.awaitility.Awaitility.await;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import lombok.SneakyThrows;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@TestPropertySource(
    properties = "spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 10000")
@Import(JdbcOutboxEventStore.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxDispatchIntegrationTest {

  private static final String AGGREGATE_TYPE = "StubAggregate";
  private static final Duration TIMEOUT = Duration.ofSeconds(20);
  private static final int CONCURRENCY = 4;

  @InjectSoftAssertions BDDSoftAssertions softly;
  @Autowired OutboxEventStore store;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;

  private final EventPayloadMapper payloadMapper =
      new EventPayloadMapper(JsonMapper.builder().build());
  private final List<Delivery> deliveries = new CopyOnWriteArrayList<>();
  private final List<String> aggregateIds = new ArrayList<>();

  @AfterEach
  void cleanUp() {
    aggregateIds.forEach(id -> {
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE aggregate_id = ?", id);
      jdbcTemplate.update("DELETE FROM outbox_archive WHERE aggregate_id = ?", id);
      jdbcTemplate.update("DELETE FROM outbox_sequence WHERE aggregate_id = ?", id);
      jdbcTemplate.update("DELETE FROM outbox_lock WHERE name LIKE ?", "outbox-%-" + id);
    });
  }

  @Test
  @AssertHibernateSQLCount
  void should_deliverEachEventOnceInOrder_whenWorkersCompeteForSeveralAggregates() {
    final var ids = IntStream.range(0, 5).mapToObj(index -> newAggregateId()).toList();
    ids.forEach(id -> publish(id, 0, 1, 2, 3));
    final var workers = List.of(newWorker(handler()), newWorker(handler()));

    drainConcurrently(ids, workers);

    ids.forEach(id -> softly.then(sequencesOf(id)).containsExactly(0, 1, 2, 3));
    softly.then(archivedCount(ids)).isEqualTo(20);
  }

  @Test
  @AssertHibernateSQLCount
  void should_deliverInPositionOrder_whenProducersPublishConcurrently() {
    final var id = newAggregateId();
    final var worker = newWorker(handler());
    try (final var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      IntStream.range(0, 3)
          .forEach(
              producer -> executor.execute(() -> publish(id, producer * 10, producer * 10 + 1)));
      await()
          .atMost(TIMEOUT)
          .until(() -> {
            worker.processBatch();
            return archivedCount(List.of(id)) == 6;
          });
    }

    final var expected =
        jdbcTemplate.queryForList(
            "SELECT event_id FROM outbox_archive WHERE aggregate_id = ? ORDER BY aggregate_position",
            UUID.class,
            id);
    softly.then(deliveries).extracting(Delivery::eventId).containsExactlyElementsOf(expected);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_progressOtherAggregatesAndNotRepeatEvent_whenHandlerRunsLong() {
    final var slowId = newAggregateId();
    final var fastId = newAggregateId();
    final var entered = new CompletableFuture<Void>();
    final var release = new CompletableFuture<Void>();
    publish(slowId, 0, 1);
    publish(fastId, 0);
    final var handler =
        handler(event -> {
          if (event.aggregateId().toString().equals(slowId) && event.sequence() == 0) {
            entered.complete(null);
            release.join();
          }
        });
    final var firstWorker = newWorker(handler);
    final var secondWorker = newWorker(handler);

    final var running = CompletableFuture.runAsync(firstWorker::processBatch);
    entered.get();
    await().atMost(TIMEOUT).until(() -> archivedCount(List.of(fastId)) == 1);
    secondWorker.processBatch();
    final var deliveredWhileRunning = sequencesOf(slowId);
    release.complete(null);
    running.get();
    drainConcurrently(List.of(slowId), List.of(firstWorker));

    softly.then(deliveredWhileRunning).containsExactly(0);
    softly.then(sequencesOf(slowId)).containsExactly(0, 1);
  }

  private String newAggregateId() {
    final var id = UUID.randomUUID().toString();
    aggregateIds.add(id);
    return id;
  }

  private void publish(final String aggregateId, final int... sequences) {
    aggregateIds.add(aggregateId);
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
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status -> store.append(AGGREGATE_TYPE, aggregateId, envelopes));
  }

  private RecordingHandler handler() {
    return handler(event -> {});
  }

  private RecordingHandler handler(final Consumer<StubEventOccurred> hook) {
    return new RecordingHandler(deliveries, hook);
  }

  private OutboxWorker newWorker(final RecordingHandler handler) {
    final var beanFactory = new StaticListableBeanFactory();
    beanFactory.addBean("handler", handler);
    final var clock = Clock.systemUTC();
    return new OutboxWorker(
        store,
        new JdbcTemplateLockProvider(
            JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(jdbcTemplate)
                .withTableName("outbox_lock")
                .usingDbTime()
                .build()),
        new OutboxDispatcher(
            store,
            new EventTypeResolver(
                List.<Class<? extends DomainEvent<?>>>of(StubEventOccurred.class)),
            payloadMapper,
            new EventSubscriberResolver(beanFactory),
            new TransactionTemplate(transactionManager),
            clock,
            Duration.ofMinutes(1)),
        clock,
        50,
        CONCURRENCY,
        Duration.ofMinutes(1));
  }

  private void drainConcurrently(final List<String> ids, final List<OutboxWorker> workers) {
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

  private List<Integer> sequencesOf(final String aggregateId) {
    return deliveries.stream()
        .filter(delivery -> delivery.aggregateId().equals(aggregateId))
        .map(Delivery::sequence)
        .toList();
  }

  private int pendingCount(final List<String> ids) {
    return count("outbox_pending", ids);
  }

  private int archivedCount(final List<String> ids) {
    return count("outbox_archive", ids);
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
