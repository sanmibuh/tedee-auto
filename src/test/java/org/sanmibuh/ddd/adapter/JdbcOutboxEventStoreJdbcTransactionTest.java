package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import({
  JdbcOutboxEventStore.class,
  JdbcOutboxEventStoreJdbcTransactionTest.JdbcConfiguration.class
})
class JdbcOutboxEventStoreJdbcTransactionTest {

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_storeEvent_whenUsingJdbcTransactionManager() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);

    final var actual =
        new TransactionTemplate(transactionManager)
            .execute(status -> {
              sut.append("StubAggregate", "42", List.of(event));
              final var ids =
                  jdbcTemplate.queryForList(
                      "SELECT event_id FROM outbox_pending WHERE event_id = ?",
                      UUID.class,
                      event.id());
              status.setRollbackOnly();
              return ids;
            });

    then(actual).containsExactly(event.id());
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class JdbcConfiguration {

    @Bean
    PlatformTransactionManager transactionManager(final DataSource dataSource) {
      return new JdbcTransactionManager(dataSource);
    }
  }
}
