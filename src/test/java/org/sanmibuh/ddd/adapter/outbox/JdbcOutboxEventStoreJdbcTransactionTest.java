package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

class JdbcOutboxEventStoreJdbcTransactionTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner().withUserConfiguration(JdbcConfiguration.class);

  @Test
  void should_storeEvent_whenUsingJdbcWithoutJpa() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);

    contextRunner.run(context -> {
      final var sut = context.getBean(OutboxEventStore.class);
      final var jdbcTemplate = context.getBean(JdbcTemplate.class);
      final var transactionManager = context.getBean(PlatformTransactionManager.class);
      final var attemptedAt = Instant.parse("2026-12-20T12:34:56Z");

      final var actual =
          new TransactionTemplate(transactionManager)
              .execute(status -> {
                sut.append("StubAggregate", "42", List.of(event));
                sut.recordAttempt(event.id(), attemptedAt);
                sut.recordFailure(
                    event.id(),
                    attemptedAt.plusSeconds(60),
                    new IllegalStateException("handler failed"));
                sut.archive(event.id());
                final var ids =
                    jdbcTemplate.queryForList(
                        "SELECT event_id FROM outbox_archive WHERE event_id = ?",
                        UUID.class,
                        event.id());
                status.setRollbackOnly();
                return ids;
              });

      then(actual).containsExactly(event.id());
    });
  }

  @Configuration(proxyBeanMethods = false)
  @EnableTransactionManagement
  static class JdbcConfiguration {

    @Bean(destroyMethod = "shutdown")
    EmbeddedDatabase dataSource() {
      return new EmbeddedDatabaseBuilder()
          .generateUniqueName(true)
          .setType(EmbeddedDatabaseType.H2)
          .addScript("classpath:schema/outbox.sql")
          .build();
    }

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
}
