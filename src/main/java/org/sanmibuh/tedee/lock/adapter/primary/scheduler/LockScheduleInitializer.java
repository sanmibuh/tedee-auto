package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.application.GetAllLockSchedulesQuery;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class LockScheduleInitializer implements SmartInitializingSingleton {

  private final QueryBus queryBus;
  private final LockScheduler lockScheduler;

  @Override
  public void afterSingletonsInstantiated() {
    queryBus
        .dispatch(new GetAllLockSchedulesQuery())
        .forEach(lock ->
            lock.cronExpressions().forEach(cron -> lockScheduler.schedule(lock.id(), cron)));
  }
}
