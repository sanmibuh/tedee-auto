package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import lombok.SneakyThrows;
import org.h2.tools.Server;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

class JdbcOutboxSharedDatabaseTest {

  @Test
  @SneakyThrows
  void should_continuePositions_whenIndependentContextsShareDatabase() {
    final var server = Server.createTcpServer("-tcpPort", "0", "-ifNotExists").start();
    try {
      final var url =
          "jdbc:h2:tcp://127.0.0.1:%d/mem:%s".formatted(server.getPort(), UUID.randomUUID());
      final var firstDataSource = new DriverManagerDataSource(url, "sa", "");
      final var secondDataSource = new DriverManagerDataSource(url, "sa", "");
      final var firstEvent =
          new EventEnvelope(
              UUID.randomUUID(),
              "StubEvent.First",
              """
              {"value": 1}
              """);
      final var secondEvent =
          new EventEnvelope(
              UUID.randomUUID(),
              "StubEvent.Second",
              """
              {"value": 2}
              """);
      final var expected =
          List.of(
              new PositionedEvent(firstEvent.id(), 1), new PositionedEvent(secondEvent.id(), 2));

      // Keep the in-memory database alive while both contexts connect.
      try (final var anchor = firstDataSource.getConnection();
          final var firstContext = createContext(firstDataSource);
          final var secondContext = createContext(secondDataSource)) {
        new ResourceDatabasePopulator(new ClassPathResource("schema/outbox.sql")).populate(anchor);
        final var sut = firstContext.getBean(OutboxEventStore.class);
        final var otherStore = secondContext.getBean(OutboxEventStore.class);
        final var firstTransaction =
            new TransactionTemplate(firstContext.getBean(PlatformTransactionManager.class));
        final var secondTransaction =
            new TransactionTemplate(secondContext.getBean(PlatformTransactionManager.class));

        firstTransaction.executeWithoutResult(
            status -> sut.append("StubAggregate", "42", List.of(firstEvent)));
        secondTransaction.executeWithoutResult(
            status -> otherStore.append("StubAggregate", "42", List.of(secondEvent)));

        final var actual =
            firstContext
                .getBean(JdbcTemplate.class)
                .query(
                    """
                    SELECT event_id, aggregate_position FROM outbox_pending
                    WHERE aggregate_type = ? AND aggregate_id = ? ORDER BY aggregate_position
                    """,
                    (row, rowNumber) ->
                        new PositionedEvent(
                            row.getObject("event_id", UUID.class),
                            row.getLong("aggregate_position")),
                    "StubAggregate",
                    "42");
        then(actual).isEqualTo(expected);
      }
    } finally {
      server.stop();
    }
  }

  private static AnnotationConfigApplicationContext createContext(final DataSource dataSource) {
    final var context = new AnnotationConfigApplicationContext();
    context.registerBean(DataSource.class, () -> dataSource);
    context.register(JdbcConfiguration.class);
    context.refresh();
    return context;
  }

  @Configuration(proxyBeanMethods = false)
  @EnableTransactionManagement
  static class JdbcConfiguration {

    @Bean
    JdbcTemplate jdbcTemplate(final DataSource dataSource) {
      return new JdbcTemplate(dataSource);
    }

    @Bean
    OutboxEventStore outboxEventStore(final DataSource dataSource) {
      return new JdbcOutboxEventStore(dataSource);
    }

    @Bean
    PlatformTransactionManager transactionManager(final DataSource dataSource) {
      return new JdbcTransactionManager(dataSource);
    }
  }

  record PositionedEvent(UUID id, long position) {}
}
