package org.sanmibuh.ddd.adapter.outbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import net.javacrumbs.shedlock.core.LockProvider;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(SoftAssertionsExtension.class)
class OutboxPollerTest {

  private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
  private static final Duration POLL_INTERVAL = Duration.ofSeconds(5);
  private static final int BATCH_SIZE = 7;

  private final TaskScheduler scheduler = mock(TaskScheduler.class);
  private final OutboxEventStore store = mock(OutboxEventStore.class);
  private final ScheduledFuture<?> scheduled = mock(ScheduledFuture.class);
  private final OutboxPoller sut = new OutboxPoller(scheduler, worker(), POLL_INTERVAL);

  @InjectSoftAssertions BDDSoftAssertions softly;

  @Test
  void should_schedulePollingAtFixedDelay_whenStarted() {
    sut.start();

    verify(scheduler).scheduleWithFixedDelay(any(Runnable.class), eq(POLL_INTERVAL));
  }

  @Test
  void should_processBatch_whenScheduledTaskRuns() {
    sut.start();
    final var task = ArgumentCaptor.forClass(Runnable.class);
    verify(scheduler).scheduleWithFixedDelay(task.capture(), eq(POLL_INTERVAL));

    task.getValue().run();

    verify(store).findDispatchable(NOW, BATCH_SIZE);
  }

  @Test
  void should_cancelPolling_whenStopped() {
    givenScheduledPolling();
    sut.start();

    sut.stop();

    verify(scheduled).cancel(false);
  }

  @Test
  void should_reportRunning_whenStartedAndNotWhenStopped() {
    givenScheduledPolling();
    softly.then(sut.isRunning()).isFalse();

    sut.start();
    softly.then(sut.isRunning()).isTrue();

    sut.stop();
    softly.then(sut.isRunning()).isFalse();
  }

  private void givenScheduledPolling() {
    when(scheduler.scheduleWithFixedDelay(any(Runnable.class), any(Duration.class)))
        .thenAnswer(invocation -> scheduled);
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
