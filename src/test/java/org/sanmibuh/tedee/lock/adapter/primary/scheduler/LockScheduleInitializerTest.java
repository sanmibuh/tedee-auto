package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.application.GetAllLockSchedulesQuery;
import org.sanmibuh.tedee.lock.projection.LockScheduleProjection;
import org.springframework.boot.DefaultApplicationArguments;

@ExtendWith(MockitoExtension.class)
class LockScheduleInitializerTest {

  private static final int DEVICE_ID = 12345;
  private static final int OTHER_DEVICE_ID = 67890;
  private static final String CRON = "0 0 0,22 * * *";
  private static final String OTHER_CRON = "0 30 6 * * *";

  @Mock QueryBus queryBus;
  @Mock LockScheduler lockScheduler;

  @InjectMocks LockScheduleInitializer sut;

  @Test
  void should_scheduleAllPersistedLockCronExpressions_whenApplicationStarts() {
    given(queryBus.dispatch(new GetAllLockSchedulesQuery()))
        .willReturn(
            List.of(
                new LockScheduleProjection(DEVICE_ID, List.of(CRON, OTHER_CRON)),
                new LockScheduleProjection(OTHER_DEVICE_ID, List.of(CRON))));

    sut.run(new DefaultApplicationArguments());

    verify(lockScheduler).schedule(DEVICE_ID, CRON);
    verify(lockScheduler).schedule(DEVICE_ID, OTHER_CRON);
    verify(lockScheduler).schedule(OTHER_DEVICE_ID, CRON);
    verifyNoMoreInteractions(lockScheduler);
  }
}
