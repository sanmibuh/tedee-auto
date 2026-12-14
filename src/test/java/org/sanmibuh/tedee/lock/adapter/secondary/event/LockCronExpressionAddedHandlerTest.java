package org.sanmibuh.tedee.lock.adapter.secondary.event;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionAdded;

@ExtendWith(MockitoExtension.class)
class LockCronExpressionAddedHandlerTest {

  @Mock LockScheduler lockScheduler;

  @InjectMocks LockCronExpressionAddedHandler sut;

  @Test
  void should_scheduleLockCloseTask_whenHandlingLockCronExpressionAdded() {
    sut.handle(
        new LockCronExpressionAdded(
            DomainContextFixture.metadata(), 42, "Front door", "0 30 23 * * *"));

    verify(lockScheduler).schedule(42, "0 30 23 * * *");
  }
}
