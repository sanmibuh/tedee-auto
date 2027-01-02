package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.awaitility.Awaitility.await;
import static org.sanmibuh.ddd.adapter.outbox.OutboxTestHarness.TIMEOUT;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.adapter.InMemoryCommandBus;
import org.sanmibuh.ddd.adapter.InMemoryTransactionalCommandBus;
import org.sanmibuh.ddd.adapter.TransactionalCommandBus;
import org.sanmibuh.ddd.adapter.outbox.OutboxEventBusTest.StubAggregate;
import org.sanmibuh.ddd.adapter.outbox.OutboxEventBusTest.StubEventOccurred;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.ddd.port.CommandHandler;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.ddd.port.EventBus;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

class OutboxCommandDispatchIntegrationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(Infrastructure.class, OutboxDispatchConfiguration.class)
          .withPropertyValues(
              "sanmibuh.outbox.dispatch.poll-interval=100ms",
              "sanmibuh.outbox.dispatch.retry-delay=100ms");

  @Test
  void should_runCommandAndDeliverItsEvent_whenHandlerDispatchesCommand() {
    runner.run(context -> {
      final var jdbc = context.getBean(JdbcTemplate.class);

      publishTrigger(context);

      await()
          .atMost(TIMEOUT)
          .untilAsserted(() -> {
            then(count(jdbc, "command_log")).isEqualTo(1);
            then(context.getBean(FollowUps.class).received).hasSize(1);
            then(count(jdbc, "outbox_pending")).isZero();
            then(count(jdbc, "outbox_archive")).isEqualTo(2);
          });
    });
  }

  @Test
  void should_rollbackCommandAndRetryWholeEvent_whenCommandFailsAfterWriting() {
    runner.run(context -> {
      final var jdbc = context.getBean(JdbcTemplate.class);
      context.getBean(RecordCommandHandler.class).failNext.set(true);

      publishTrigger(context);

      await()
          .atMost(TIMEOUT)
          .untilAsserted(() -> {
            then(count(jdbc, "outbox_pending")).isZero();
            then(count(jdbc, "outbox_archive")).isEqualTo(2);
          });
      then(count(jdbc, "command_log")).isEqualTo(1);
      then(context.getBean(FollowUps.class).received).hasSize(1);
      then(jdbc.queryForList(
              "SELECT attempt_count FROM outbox_archive WHERE event_type LIKE '%StubEventOccurred'",
              Integer.class))
          .containsExactly(2);
    });
  }

  private static void publishTrigger(final AssertableApplicationContext context) {
    new TransactionTemplate(context.getBean(PlatformTransactionManager.class))
        .executeWithoutResult(status ->
            context
                .getBean(EventBus.class)
                .publish(
                    new StubAggregate(
                        new StubEventOccurred(
                            new EventMetadata(UUID.randomUUID(), Instant.now(), "tester"), 42))));
  }

  private static int count(final JdbcTemplate jdbc, final String table) {
    return jdbc.queryForList("SELECT COUNT(*) FROM " + table, Integer.class).getFirst();
  }

  record RecordCommand() implements Command {}

  record FollowUpOccurred(EventMetadata metadata, Integer aggregateId) implements TestDomainEvent {}

  static final class FollowUps {

    final List<FollowUpOccurred> received = new CopyOnWriteArrayList<>();
  }

  @RequiredArgsConstructor
  static final class DispatchCommandOnTrigger implements DomainEventHandler<StubEventOccurred> {

    private final TransactionalCommandBus commandBus;

    @Override
    public void handle(final StubEventOccurred event) {
      commandBus.dispatch(new RecordCommand());
    }
  }

  @RequiredArgsConstructor
  static final class RecordCommandHandler extends CommandHandler<RecordCommand, StubAggregate> {

    private final JdbcTemplate jdbc;
    final AtomicBoolean failNext = new AtomicBoolean();

    @Override
    protected StubAggregate execute(final RecordCommand command) {
      jdbc.update("INSERT INTO command_log (note) VALUES ('recorded')");
      if (failNext.getAndSet(false)) {
        throw new IllegalStateException("command failed");
      }
      return new StubAggregate(
          new FollowUpOccurred(new EventMetadata(UUID.randomUUID(), Instant.now(), "tester"), 42));
    }
  }

  @RequiredArgsConstructor
  static final class RecordFollowUp implements DomainEventHandler<FollowUpOccurred> {

    private final FollowUps followUps;

    @Override
    public void handle(final FollowUpOccurred event) {
      followUps.received.add(event);
    }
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
      final var populator =
          new ResourceDatabasePopulator(new ClassPathResource("schema/outbox.sql"));
      populator.addScript(
          new ByteArrayResource(
              "CREATE TABLE command_log (id BIGINT AUTO_INCREMENT PRIMARY KEY, note VARCHAR(32));"
                  .getBytes(StandardCharsets.UTF_8)));
      populator.execute(dataSource);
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
    TaskScheduler taskScheduler() {
      final var scheduler = new ThreadPoolTaskScheduler();
      scheduler.setPoolSize(1);
      scheduler.initialize();
      return scheduler;
    }

    @Bean
    List<Class<? extends DomainEvent<?>>> outboxEventTypes() {
      return List.of(StubEventOccurred.class, FollowUpOccurred.class);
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

    @Bean
    TransactionalCommandBus commandBus(
        final List<CommandHandler<?, ?>> handlers, final EventBus eventBus) {
      return new InMemoryTransactionalCommandBus(new InMemoryCommandBus(handlers, eventBus));
    }

    @Bean
    FollowUps followUps() {
      return new FollowUps();
    }

    @Bean
    RecordCommandHandler recordCommandHandler(final JdbcTemplate jdbc) {
      return new RecordCommandHandler(jdbc);
    }

    @Bean
    DispatchCommandOnTrigger dispatchCommandOnTrigger(final TransactionalCommandBus commandBus) {
      return new DispatchCommandOnTrigger(commandBus);
    }

    @Bean
    RecordFollowUp recordFollowUp(final FollowUps followUps) {
      return new RecordFollowUp(followUps);
    }
  }
}
