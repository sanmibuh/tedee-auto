package org.sanmibuh.tedee.lock.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.ID;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.NAME;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.snapshot;

import java.util.List;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.DomainContextMother;
import org.sanmibuh.tedee.lock.domain.Lock;
import org.sanmibuh.tedee.lock.domain.LockRepository;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionAdded;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionRemoved;
import org.sanmibuh.tedee.lock.domain.exception.CronExpressionNotFoundException;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class UpdateLockCronExpressionHandlerTest {

  private static final String WEEKDAYS_AT_22 = "0 0 22 * * MON-FRI";
  private static final String NIGHTLY = "0 30 23 * * *";

  @Mock LockRepository repository;

  @InjectMocks UpdateLockCronExpressionHandler sut;

  @Captor ArgumentCaptor<Lock> savedLock;

  @InjectSoftAssertions BDDSoftAssertions softly;

  @Test
  void should_replaceCronExpression_whenUpdatingExpression() {
    given(repository.get(new LockId(ID)))
        .willReturn(
            new Lock(snapshot(LockState.OPEN, WEEKDAYS_AT_22), DomainContextMother.context()));

    final var actual = sut.handle(new UpdateLockCronExpressionCommand(ID, WEEKDAYS_AT_22, NIGHTLY));

    verify(repository).save(savedLock.capture());
    then(actual).isSameAs(savedLock.getValue());
    final var expected = snapshot(LockState.OPEN, NIGHTLY);
    softly.then(actual.snapshot()).isEqualTo(expected);
    softly
        .then(actual.domainEvents())
        .containsExactly(
            new LockCronExpressionRemoved(DomainContextMother.metadata(), ID, NAME, WEEKDAYS_AT_22),
            new LockCronExpressionAdded(DomainContextMother.metadata(), ID, NAME, NIGHTLY));
  }

  @Test
  void should_throwException_whenOldCronExpressionIsAbsent() {
    given(repository.get(new LockId(ID)))
        .willReturn(new Lock(snapshot(LockState.OPEN), DomainContextMother.context()));

    thenThrownBy(() -> sut.handle(new UpdateLockCronExpressionCommand(ID, WEEKDAYS_AT_22, NIGHTLY)))
        .isInstanceOf(CronExpressionNotFoundException.class)
        .hasMessage("schedule.cron.not_found")
        .hasFieldOrPropertyWithValue("args", List.of(WEEKDAYS_AT_22));

    verify(repository, never()).save(any(Lock.class));
  }
}
