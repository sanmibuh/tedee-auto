package org.sanmibuh.ddd.adapter.outbox;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.sanmibuh.tedee.lock.adapter.secondary.persistence.TedeeLockRepository;
import org.sanmibuh.tedee.lock.adapter.secondary.rest.LockGateway;
import org.sanmibuh.tedee.lock.domain.LockSnapshot;
import org.sanmibuh.tedee.lock.domain.vo.LockState;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import({JdbcOutboxEventStore.class, TedeeLockRepository.class})
class JdbcOutboxEventStoreAtomicityTest {

  private static final int LOCK_ID = 42391;

  @InjectSoftAssertions BDDSoftAssertions softly;
  @MockitoBean LockGateway lockGateway;
  @Autowired OutboxEventStore sut;
  @Autowired TedeeLockRepository lockRepository;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount(selects = 2, inserts = 2, updates = 1)
  void should_rollbackAggregateAndEvents_whenPayloadIsInvalidJson() {
    final var first =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.First",
            """
            {"value": 1}
            """);
    final var invalid =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Invalid",
            """
            {"value":
            """);
    final var snapshot =
        new LockSnapshot(LOCK_ID, "Front door", LockState.OPEN, List.of("0 30 23 * * *"));

    softly
        .thenThrownBy(() ->
            new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                  lockRepository.save(snapshot);
                  sut.append("Lock", Integer.toString(LOCK_ID), List.of(first));
                  softly
                      .then(
                          jdbcTemplate.queryForList(
                              "SELECT event_id FROM outbox_pending WHERE event_id = ?",
                              UUID.class,
                              first.id()))
                      .containsExactly(first.id());
                  sut.append("Lock", Integer.toString(LOCK_ID), List.of(invalid));
                }))
        .isInstanceOf(DataIntegrityViolationException.class);

    softly
        .then(jdbcTemplate.queryForList("SELECT id FROM lock WHERE id = ?", Integer.class, LOCK_ID))
        .isEmpty();
    softly
        .then(
            jdbcTemplate.queryForList(
                "SELECT event_id FROM outbox_pending WHERE event_id IN (?, ?)",
                UUID.class,
                first.id(),
                invalid.id()))
        .isEmpty();
  }
}
