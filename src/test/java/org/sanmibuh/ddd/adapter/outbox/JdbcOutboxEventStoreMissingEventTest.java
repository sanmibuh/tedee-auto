package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreMissingEventTest {

  @Autowired OutboxEventStore sut;

  @ParameterizedTest
  @EnumSource(Operation.class)
  @AssertHibernateSQLCount
  void should_rejectOperation_whenEventIsNotPending(final Operation operation) {
    final var eventId = UUID.randomUUID();
    final var timestamp = Instant.parse("2026-12-20T12:34:56Z");

    thenThrownBy(
            () -> {
              switch (operation) {
                case RECORD_ATTEMPT -> sut.recordAttempt(eventId, timestamp);
                case RECORD_FAILURE ->
                    sut.recordFailure(
                        eventId, timestamp, new IllegalStateException("handler failed"));
                case ARCHIVE -> sut.archive(eventId);
              }
            })
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(eventId.toString());
  }

  enum Operation {
    RECORD_ATTEMPT,
    RECORD_FAILURE,
    ARCHIVE
  }
}
