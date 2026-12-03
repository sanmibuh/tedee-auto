package org.sanmibuh.tedee.lock.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.ID;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.snapshot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.lock.domain.Lock;
import org.sanmibuh.tedee.lock.domain.LockRepository;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

@ExtendWith(MockitoExtension.class)
class UpdateLockCronExpressionHandlerTest {

  private static final String WEEKDAYS_AT_22 = "0 0 22 * * MON-FRI";
  private static final String NIGHTLY = "0 30 23 * * *";

  @Mock LockRepository repository;

  @InjectMocks UpdateLockCronExpressionHandler sut;

  @Captor ArgumentCaptor<Lock> savedLock;

  @Test
  void should_replaceCronExpression_whenUpdatingExpression() {
    given(repository.get(new LockId(ID)))
        .willReturn(new Lock(snapshot(LockState.OPEN, WEEKDAYS_AT_22)));

    sut.handle(new UpdateLockCronExpressionCommand(ID, WEEKDAYS_AT_22, NIGHTLY));

    verify(repository).save(savedLock.capture());
    final var actual = savedLock.getValue().snapshot();
    final var expected = snapshot(LockState.OPEN, NIGHTLY);
    then(actual).isEqualTo(expected);
  }
}
