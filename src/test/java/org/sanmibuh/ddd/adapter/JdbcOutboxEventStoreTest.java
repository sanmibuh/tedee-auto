package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreTest {

  @Autowired OutboxEventStore sut;

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_rejectPublication_whenNoTransactionIsActive() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);

    thenThrownBy(() -> sut.append("StubAggregate", "42", List.of(event)))
        .isInstanceOf(IllegalTransactionStateException.class)
        .hasMessageContaining("transaction");
  }
}
