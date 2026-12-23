package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import net.javacrumbs.shedlock.core.LockProvider;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

class OutboxPostCommitSignalTest {

  private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
  private static final int BATCH_SIZE = 7;

  private final OutboxEventStore store = mock(OutboxEventStore.class);
  private final List<Runnable> submitted = new ArrayList<>();
  private final TransactionTemplate transaction =
      new TransactionTemplate(
          new DataSourceTransactionManager(new DriverManagerDataSource("jdbc:h2:mem:signal")));
  private final OutboxPostCommitSignal sut = new OutboxPostCommitSignal(submitted::add, worker());

  @Test
  void should_notSubmitProcessing_whenTransactionIsStillOpen() {
    transaction.executeWithoutResult(status -> {
      sut.signal();

      then(submitted).isEmpty();
    });
  }

  @Test
  void should_submitProcessing_whenTransactionCommits() {
    transaction.executeWithoutResult(status -> sut.signal());

    then(submitted).hasSize(1);
  }

  @Test
  void should_processBatch_whenSubmittedTaskRuns() {
    transaction.executeWithoutResult(status -> sut.signal());

    submitted.getFirst().run();

    verify(store).findDispatchable(NOW, BATCH_SIZE);
  }

  @Test
  void should_notSubmitProcessing_whenTransactionRollsBack() {
    transaction.executeWithoutResult(status -> {
      sut.signal();
      status.setRollbackOnly();
    });

    then(submitted).isEmpty();
  }

  private OutboxWorker worker() {
    final var clock = Clock.fixed(NOW, ZoneOffset.UTC);
    return new OutboxWorker(
        store,
        mock(LockProvider.class),
        new OutboxDispatcher(
            store,
            new EventTypeResolver(List.<Class<? extends DomainEvent<?>>>of()),
            new EventPayloadMapper(JsonMapper.builder().build()),
            new EventSubscriberResolver(new StaticListableBeanFactory()),
            TransactionOperations.withoutTransaction(),
            clock,
            Duration.ofSeconds(30)),
        clock,
        BATCH_SIZE,
        1,
        Duration.ofMinutes(1));
  }
}
