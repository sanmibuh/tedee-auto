package org.sanmibuh.tedee.lock.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionAdded;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class LockCronExpressionAddedHandler
    implements DomainEventHandler<LockCronExpressionAdded> {

  private final LockScheduler lockScheduler;

  @Override
  public void handle(final LockCronExpressionAdded event) {
    lockScheduler.schedule(event.aggregateId(), event.cronExpression());
  }
}
