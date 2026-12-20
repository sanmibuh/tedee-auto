package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ContextConfiguration;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStoreIncompatibleTransactionTest.OutboxConfiguration.class)
class JdbcOutboxEventStoreIncompatibleTransactionTest {

  @Autowired OutboxEventStore sut;

  @Test
  @AssertHibernateSQLCount
  void should_rejectPublication_whenTransactionUsesAnotherDataSource() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);

    thenThrownBy(() -> sut.append("StubAggregate", "42", List.of(event)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("transaction");
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class OutboxConfiguration {

    @Bean
    OutboxEventStore outboxEventStore() {
      final var dataSource = new DriverManagerDataSource("jdbc:h2:mem:another", "sa", "");
      return new JdbcOutboxEventStore(dataSource);
    }
  }
}
