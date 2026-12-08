package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.application.GetAllLockSchedulesQuery;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class LockScheduleInitializer implements ApplicationRunner {

  private final QueryBus queryBus;
  private final LockScheduler lockScheduler;

  @Override
  public void run(final ApplicationArguments args) {
    queryBus
        .dispatch(new GetAllLockSchedulesQuery())
        .forEach(lock ->
            lock.cronExpressions().forEach(cron -> lockScheduler.schedule(lock.id(), cron)));
  }
}
