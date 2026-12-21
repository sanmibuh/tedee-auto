package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Duration;
import java.time.Instant;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxLockProviderTest {

  private static final Duration LEASE = Duration.ofMinutes(1);

  @Autowired JdbcTemplate jdbcTemplate;
  @InjectSoftAssertions BDDSoftAssertions softly;
  LockProvider sut;

  @BeforeEach
  void setUp() {
    jdbcTemplate.update("DELETE FROM outbox_lock");
    sut =
        new JdbcTemplateLockProvider(
            JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(jdbcTemplate)
                .withTableName("outbox_lock")
                .usingDbTime()
                .build());
  }

  @Test
  @AssertHibernateSQLCount
  void should_refuseSecondLock_whenSameAggregateIsLocked() {
    final var first = sut.lock(configuration("outbox-Lock-1"));

    final var actual = sut.lock(configuration("outbox-Lock-1"));

    softly.then(first).isPresent();
    softly.then(actual).isEmpty();
    first.orElseThrow().unlock();
  }

  @Test
  @AssertHibernateSQLCount
  void should_grantLock_whenOtherAggregateIsLocked() {
    final var first = sut.lock(configuration("outbox-Lock-1"));

    final var actual = sut.lock(configuration("outbox-Lock-2"));

    then(actual).isPresent();
    first.orElseThrow().unlock();
    actual.orElseThrow().unlock();
  }

  @Test
  @AssertHibernateSQLCount
  void should_grantLock_whenAggregateWasUnlocked() {
    sut.lock(configuration("outbox-Lock-1")).orElseThrow().unlock();

    final var actual = sut.lock(configuration("outbox-Lock-1"));

    then(actual).isPresent();
    actual.orElseThrow().unlock();
  }

  private static LockConfiguration configuration(final String name) {
    return new LockConfiguration(Instant.now(), name, LEASE, Duration.ZERO);
  }
}
