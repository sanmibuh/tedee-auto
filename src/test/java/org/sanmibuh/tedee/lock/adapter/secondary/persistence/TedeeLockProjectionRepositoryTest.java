package org.sanmibuh.tedee.lock.adapter.secondary.persistence;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.lock.adapter.secondary.rest.LockGateway;
import org.sanmibuh.tedee.lock.adapter.secondary.rest.LockView;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.domain.vo.LockState;
import org.sanmibuh.tedee.lock.projection.LockProjection;
import org.sanmibuh.tedee.lock.projection.LockScheduleProjection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

@RepositoryTest
@Import(TedeeLockProjectionRepository.class)
class TedeeLockProjectionRepositoryTest {

  private static final int DEVICE_ID = 42;
  private static final String NAME = "Front door";
  private static final String WEEKDAYS_AT_22 = "0 0 22 * * MON-FRI";
  private static final String NIGHTLY = "0 30 23 * * *";

  @MockitoBean LockGateway lockGateway;

  @Autowired TedeeLockProjectionRepository sut;

  @Nested
  class FindingAllLocks {

    @Test
    @Sql("/sql/lock-with-cron-expressions.sql")
    @AssertHibernateSQLCount(selects = 2)
    void should_returnAllLocksWithPersistedCronExpressions_whenFindingAllLocks() {
      given(lockGateway.findAll())
          .willReturn(
              List.of(
                  new LockView(DEVICE_ID, NAME, LockState.OPEN),
                  new LockView(7, "Back door", LockState.CLOSED)));

      final var actual = sut.findAll();

      then(actual)
          .containsExactly(
              new LockProjection(DEVICE_ID, NAME, List.of(WEEKDAYS_AT_22, NIGHTLY)),
              new LockProjection(7, "Back door", List.of()));
    }
  }

  @Nested
  class FindingAllSchedules {

    @Test
    @Sql("/sql/lock-with-cron-expressions.sql")
    @AssertHibernateSQLCount(selects = 2)
    void should_returnPersistedLockSchedules_whenFindingAllSchedules() {
      final var actual = sut.findAllSchedules();

      then(actual)
          .containsExactly(new LockScheduleProjection(DEVICE_ID, List.of(WEEKDAYS_AT_22, NIGHTLY)));
    }
  }

  @Nested
  class GettingLock {

    @Test
    @Sql("/sql/lock-with-cron-expressions.sql")
    @AssertHibernateSQLCount(selects = 2)
    void should_returnLockWithPersistedCronExpressions_whenGettingLock() {
      given(lockGateway.get(new LockId(DEVICE_ID)))
          .willReturn(new LockView(DEVICE_ID, NAME, LockState.OPEN));

      final var actual = sut.get(DEVICE_ID);

      then(actual).isEqualTo(new LockProjection(DEVICE_ID, NAME, List.of(WEEKDAYS_AT_22, NIGHTLY)));
    }

    @Test
    @AssertHibernateSQLCount(selects = 1)
    void should_returnLockWithoutCronExpressions_whenLockWasNeverSaved() {
      given(lockGateway.get(new LockId(DEVICE_ID)))
          .willReturn(new LockView(DEVICE_ID, NAME, LockState.OPEN));

      final var actual = sut.get(DEVICE_ID);

      then(actual).isEqualTo(new LockProjection(DEVICE_ID, NAME, List.of()));
    }
  }
}
