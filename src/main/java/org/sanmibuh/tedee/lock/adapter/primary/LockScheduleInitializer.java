package org.sanmibuh.tedee.lock.adapter.primary;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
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
    // No-op
  }
}
