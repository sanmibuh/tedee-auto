package org.sanmibuh.tedee.lock.adapter.secondary.persistence;

import static org.assertj.core.api.BDDAssertions.then;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.lock.projection.schedule.LockScheduleProjection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;

@RepositoryTest
@Import(TedeeLockScheduleProjectionRepository.class)
class TedeeLockScheduleProjectionRepositoryTest {

  private static final int DEVICE_ID = 42;
  private static final String WEEKDAYS_AT_22 = "0 0 22 * * MON-FRI";
  private static final String NIGHTLY = "0 30 23 * * *";

  @Autowired TedeeLockScheduleProjectionRepository sut;

  @Test
  @Sql("/sql/lock-with-cron-expressions.sql")
  @AssertHibernateSQLCount(selects = 2)
  void should_returnPersistedLockSchedules_whenFindingAllSchedules() {
    final var actual = sut.findAll();

    then(actual)
        .containsExactly(new LockScheduleProjection(DEVICE_ID, List.of(WEEKDAYS_AT_22, NIGHTLY)));
  }
}
