package org.sanmibuh.tedee.lock.adapter.secondary.event;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionRemoved;

@ExtendWith(MockitoExtension.class)
class LockCronExpressionRemovedHandlerTest {

  @Mock LockScheduler lockScheduler;

  @InjectMocks LockCronExpressionRemovedHandler sut;

  @Test
  void should_cancelLockCloseTask_whenHandlingLockCronExpressionRemoved() {
    sut.handle(
        new LockCronExpressionRemoved(
            DomainContextFixture.metadata(), 42, "Front door", "0 30 23 * * *"));

    verify(lockScheduler).cancel(42, "0 30 23 * * *");
  }
}
