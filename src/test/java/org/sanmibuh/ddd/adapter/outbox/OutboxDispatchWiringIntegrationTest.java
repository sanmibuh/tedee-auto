package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.awaitility.Awaitility.await;
import static org.sanmibuh.ddd.adapter.outbox.OutboxTestHarness.TIMEOUT;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledFuture;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.DomainContextMother;
import org.sanmibuh.ddd.adapter.outbox.OutboxEventBusTest.StubAggregate;
import org.sanmibuh.ddd.adapter.outbox.OutboxEventBusTest.StubEventOccurred;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.ddd.port.EventBus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

class OutboxDispatchWiringIntegrationTest {

  private static final Duration QUICK_POLLING = Duration.ofMillis(100);
  private static final Duration NEGATIVE_WINDOW = Duration.ofMillis(500);

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(Infrastructure.class, OutboxDispatchConfiguration.class);

  @Test
  void should_deliverEventAfterCommit_whenPollingNeverRuns() {
    runner
        .withPropertyValues(pollInterval(QUICK_POLLING), "test.polling=false")
        .run(context -> {
          final var handled = context.getBean(Handled.class).events;

          publish(context);

          await().atMost(TIMEOUT).untilAsserted(() -> then(handled).hasSize(1));
        });
  }

  @Test
  void should_notDeliverEvent_whenPublicationRollsBack() {
    runner
        .withPropertyValues(pollInterval(QUICK_POLLING))
        .run(context -> {
          final var handled = context.getBean(Handled.class).events;

          new TransactionTemplate(context.getBean(PlatformTransactionManager.class))
              .executeWithoutResult(status -> {
                context.getBean(EventBus.class).publish(new StubAggregate(newEvent()));
                status.setRollbackOnly();
              });

          await()
              .during(NEGATIVE_WINDOW)
              .atMost(TIMEOUT)
              .untilAsserted(() -> then(handled).isEmpty());
        });
  }

  @Test
  void should_recoverEvent_whenNoSignalWasSent() {
    runner
        .withPropertyValues(pollInterval(QUICK_POLLING))
        .run(context -> {
          final var handled = context.getBean(Handled.class).events;

          appendWithoutSignal(context);

          await().atMost(TIMEOUT).untilAsserted(() -> then(handled).hasSize(1));
        });
  }

  @Test
  void should_stopPolling_whenPollerIsStopped() {
    runner
        .withPropertyValues(pollInterval(QUICK_POLLING), "test.polling=false")
        .run(context -> {
          final var handled = context.getBean(Handled.class).events;
          final var poller = context.getBean(OutboxPoller.class);

          poller.stop();
          poller.stop();
          appendWithoutSignal(context);
          context.getBean(GatedScheduler.class).openGate();

          await()
              .during(NEGATIVE_WINDOW)
              .atMost(TIMEOUT)
              .untilAsserted(() -> then(handled).isEmpty());
        });
  }

  private static void appendWithoutSignal(final AssertableApplicationContext context) {
    new TransactionTemplate(context.getBean(PlatformTransactionManager.class))
        .executeWithoutResult(status ->
            context
                .getBean(OutboxEventStore.class)
                .append(
                    "StubAggregate",
                    "42",
                    List.of(envelope(context.getBean(EventPayloadMapper.class)))));
  }

  private static void publish(final AssertableApplicationContext context) {
    new TransactionTemplate(context.getBean(PlatformTransactionManager.class))
        .executeWithoutResult(
            status -> context.getBean(EventBus.class).publish(new StubAggregate(newEvent())));
  }

  private static StubEventOccurred newEvent() {
    return new StubEventOccurred(DomainContextMother.metadata(), 42);
  }

  private static EventEnvelope envelope(final EventPayloadMapper payloadMapper) {
    final var event =
        new StubEventOccurred(
            new org.sanmibuh.ddd.domain.EventMetadata(
                UUID.randomUUID(), DomainContextMother.metadata().occurredAt(), "tester"),
            42);
    return new EventEnvelope(
        event.metadata().eventId(),
        EventTypeResolver.identifierOf(event),
        payloadMapper.write(event));
  }

  private static String pollInterval(final Duration interval) {
    return "sanmibuh.outbox.dispatch.poll-interval=" + interval.toMillis() + "ms";
  }

  static final class GatedScheduler extends ThreadPoolTaskScheduler {

    private volatile boolean open;

    GatedScheduler(final boolean open) {
      this.open = open;
    }

    void openGate() {
      open = true;
    }

    @Override
    public ScheduledFuture<?> scheduleWithFixedDelay(final Runnable task, final Duration delay) {
      return super.scheduleWithFixedDelay(
          () -> {
            if (open) {
              task.run();
            }
          },
          delay);
    }
  }

  static final class Handled {

    final List<StubEventOccurred> events = new CopyOnWriteArrayList<>();
  }

  @Configuration
  @EnableTransactionManagement
  static class Infrastructure {

    @Bean
    DataSource dataSource() {
      final var dataSource =
          new DriverManagerDataSource(
              "jdbc:h2:mem:%s;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000".formatted(UUID.randomUUID()),
              "sa",
              "");
      new ResourceDatabasePopulator(new ClassPathResource("schema/outbox.sql")).execute(dataSource);
      return dataSource;
    }

    @Bean
    PlatformTransactionManager transactionManager(final DataSource dataSource) {
      return new DataSourceTransactionManager(dataSource);
    }

    @Bean
    JdbcTemplate jdbcTemplate(final DataSource dataSource) {
      return new JdbcTemplate(dataSource);
    }

    @Bean
    Clock clock() {
      return Clock.systemUTC();
    }

    @Bean
    JsonMapper jsonMapper() {
      return JsonMapper.builder().build();
    }

    @Bean(destroyMethod = "shutdown")
    GatedScheduler taskScheduler(@Value("${test.polling:true}") final boolean pollingOpen) {
      final var scheduler = new GatedScheduler(pollingOpen);
      scheduler.setPoolSize(1);
      scheduler.initialize();
      return scheduler;
    }

    @Bean
    List<Class<? extends DomainEvent<?>>> outboxEventTypes() {
      return List.of(StubEventOccurred.class);
    }

    @Bean
    Handled handled() {
      return new Handled();
    }

    @Bean
    DomainEventHandler<StubEventOccurred> handler(final Handled handled) {
      return handled.events::add;
    }

    @Bean
    EventPayloadMapper payloadMapper(final JsonMapper jsonMapper) {
      return new EventPayloadMapper(jsonMapper);
    }

    @Bean
    EventBus outboxEventBus(
        final OutboxEventStore store,
        final EventPayloadMapper payloadMapper,
        final OutboxPostCommitSignal signal) {
      return new OutboxEventBus(store, payloadMapper, new EventEnvelopeFactory(), signal);
    }
  }
}
