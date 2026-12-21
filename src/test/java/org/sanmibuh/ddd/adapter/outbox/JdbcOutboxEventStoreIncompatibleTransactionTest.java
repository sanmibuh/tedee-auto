package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ContextConfiguration;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStoreIncompatibleTransactionTest.OutboxConfiguration.class)
class JdbcOutboxEventStoreIncompatibleTransactionTest {

  private final EventEnvelope event =
      new EventEnvelope(
          UUID.randomUUID(),
          "StubEvent.Occurred",
          """
          {"value": 1}
          """);

  @Autowired OutboxEventStore sut;
  @Autowired OutboxResources outboxResources;

  @Test
  @AssertHibernateSQLCount
  void should_rejectPublication_whenTransactionUsesAnotherDataSource() {
    thenThrownBy(() -> sut.append("StubAggregate", "42", List.of(event)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("transaction");
  }

  @Test
  @AssertHibernateSQLCount
  void should_rejectArchiving_whenTransactionUsesAnotherDataSource() {
    thenThrownBy(() -> sut.archive(event.id()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("transaction");
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  @AssertHibernateSQLCount
  void should_rejectAttemptUpdates_whenTransactionUsesAnotherDataSource(
      final boolean recordFailure) {
    final var timestamp = Instant.parse("2026-12-20T12:34:56Z");

    thenThrownBy(
            () -> {
              if (recordFailure) {
                sut.recordFailure(
                    event.id(), timestamp, new IllegalStateException("handler failed"));
              } else {
                sut.recordAttempt(event.id(), timestamp);
              }
            })
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("transaction");
  }

  @Test
  @AssertHibernateSQLCount
  void should_rejectPublication_whenAnotherDataSourceIsBoundWithoutItsOwnTransaction() {
    DataSourceUtils.getConnection(outboxResources.dataSource());

    thenThrownBy(() -> sut.append("StubAggregate", "42", List.of(event)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("transaction");
  }

  record OutboxResources(DataSource dataSource) {}

  @TestConfiguration(proxyBeanMethods = false)
  static class OutboxConfiguration {

    @Bean
    OutboxResources outboxResources() {
      return new OutboxResources(new DriverManagerDataSource("jdbc:h2:mem:another", "sa", ""));
    }

    @Bean
    OutboxEventStore outboxEventStore(final OutboxResources resources) {
      return new JdbcOutboxEventStore(resources.dataSource());
    }
  }
}
