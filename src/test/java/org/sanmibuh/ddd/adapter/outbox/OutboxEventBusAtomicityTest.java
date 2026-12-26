package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.catchThrowable;
import static org.mockito.Mockito.mock;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.domain.DomainContext;
import org.sanmibuh.ddd.port.EventBus;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.sanmibuh.tedee.lock.adapter.secondary.persistence.TedeeLockRepository;
import org.sanmibuh.tedee.lock.adapter.secondary.rest.LockGateway;
import org.sanmibuh.tedee.lock.domain.Lock;
import org.sanmibuh.tedee.lock.domain.LockSnapshot;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionAdded;
import org.sanmibuh.tedee.lock.domain.vo.CronExpression;
import org.sanmibuh.tedee.lock.domain.vo.LockState;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import({
  JdbcOutboxEventStore.class,
  TedeeLockRepository.class,
  OutboxEventBusAtomicityTest.Config.class
})
class OutboxEventBusAtomicityTest {

  @InjectSoftAssertions BDDSoftAssertions softly;
  @MockitoBean LockGateway lockGateway;
  @Autowired EventBus sut;
  @Autowired TedeeLockRepository lockRepository;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount(selects = 2, inserts = 2, updates = 1)
  void should_commitAggregateAndEvents_whenPublicationSucceeds() {
    final var lockId = ThreadLocalRandom.current().nextInt(1_000_000, Integer.MAX_VALUE);
    final var context = new DomainContext(UUID::randomUUID, Clock.systemUTC(), () -> "test");
    final var lock =
        new Lock(
            new LockSnapshot(lockId, "Front door", LockState.OPEN, List.of("0 30 23 * * *")),
            context);
    lock.reportConnected();
    final var eventId = lock.domainEvents().getFirst().metadata().eventId();

    try {
      new TransactionTemplate(transactionManager)
          .executeWithoutResult(status -> {
            lockRepository.save(lock.snapshot());
            sut.publish(lock);
            softly.then(persistedLockIds(lockId)).containsExactly(lockId);
            softly.then(pendingEventIds(lockId)).containsExactly(eventId);
          });

      softly.then(persistedLockIds(lockId)).containsExactly(lockId);
      final var actual = pendingEventIds(lockId);
      softly.then(actual).containsExactly(eventId);
    } finally {
      deleteStoredLockAndEvents(lockId);
    }
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount(selects = 2, inserts = 2, updates = 1)
  void should_rollbackAggregateAndEvents_whenEventSerializationFails() {
    final var lockId = ThreadLocalRandom.current().nextInt(1_000_000, Integer.MAX_VALUE);
    final var context = new DomainContext(UUID::randomUUID, Clock.systemUTC(), () -> "test");
    final var lock =
        new Lock(new LockSnapshot(lockId, "Front door", LockState.OPEN, List.of()), context);
    lock.reportConnected();
    lock.addCronExpression(new CronExpression("0 30 23 * * *"));

    try {
      softly
          .thenThrownBy(() ->
              new TransactionTemplate(transactionManager)
                  .executeWithoutResult(status -> {
                    lockRepository.save(lock.snapshot());
                    softly.then(persistedLockIds(lockId)).containsExactly(lockId);
                    sut.publish(lock);
                  }))
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("deliberate serialization failure");

      softly.then(persistedLockIds(lockId)).isEmpty();
      softly.then(pendingEventIds(lockId)).isEmpty();
    } finally {
      deleteStoredLockAndEvents(lockId);
    }
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount(selects = 2, inserts = 2, updates = 1)
  void should_rollbackAggregateAndEvents_whenSerializationFailureIsCaught() {
    final var lockId = ThreadLocalRandom.current().nextInt(1_000_000, Integer.MAX_VALUE);
    final var context = new DomainContext(UUID::randomUUID, Clock.systemUTC(), () -> "test");
    final var lock =
        new Lock(new LockSnapshot(lockId, "Front door", LockState.OPEN, List.of()), context);
    lock.reportConnected();
    lock.addCronExpression(new CronExpression("0 30 23 * * *"));
    final var failure = new AtomicReference<Throwable>();

    try {
      softly
          .thenThrownBy(() ->
              new TransactionTemplate(transactionManager)
                  .executeWithoutResult(status -> {
                    lockRepository.save(lock.snapshot());
                    softly.then(persistedLockIds(lockId)).containsExactly(lockId);
                    failure.set(catchThrowable(() -> sut.publish(lock)));
                  }))
          .isInstanceOf(UnexpectedRollbackException.class);

      softly
          .then(failure.get())
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("deliberate serialization failure");
      softly.then(persistedLockIds(lockId)).isEmpty();
      softly.then(pendingEventIds(lockId)).isEmpty();
    } finally {
      deleteStoredLockAndEvents(lockId);
    }
  }

  private List<Integer> persistedLockIds(final int lockId) {
    return jdbcTemplate.queryForList("SELECT id FROM lock WHERE id = ?", Integer.class, lockId);
  }

  private List<UUID> pendingEventIds(final int lockId) {
    return jdbcTemplate.queryForList(
        "SELECT event_id FROM outbox_pending WHERE aggregate_type = ? AND aggregate_id = ?",
        UUID.class,
        "Lock",
        Integer.toString(lockId));
  }

  private void deleteStoredLockAndEvents(final int lockId) {
    jdbcTemplate.update(
        "DELETE FROM outbox_pending WHERE aggregate_type = ? AND aggregate_id = ?",
        "Lock",
        Integer.toString(lockId));
    jdbcTemplate.update(
        "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
        "Lock",
        Integer.toString(lockId));
    jdbcTemplate.update("DELETE FROM lock_cron_expression WHERE lock_id = ?", lockId);
    jdbcTemplate.update("DELETE FROM lock WHERE id = ?", lockId);
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class Config {

    @Bean
    OutboxEventBus outboxEventBus(final OutboxEventStore store) {
      final var module =
          new SimpleModule().addSerializer(LockCronExpressionAdded.class, new FailingSerializer());
      final var mapper = JsonMapper.builder().addModule(module).build();
      return new OutboxEventBus(
          store,
          new EventPayloadMapper(mapper),
          new EventEnvelopeFactory(),
          mock(OutboxPostCommitSignal.class));
    }
  }

  static final class FailingSerializer extends ValueSerializer<LockCronExpressionAdded> {

    @Override
    public void serialize(
        final LockCronExpressionAdded value,
        final JsonGenerator generator,
        final SerializationContext context) {
      throw new IllegalStateException("deliberate serialization failure");
    }
  }
}
