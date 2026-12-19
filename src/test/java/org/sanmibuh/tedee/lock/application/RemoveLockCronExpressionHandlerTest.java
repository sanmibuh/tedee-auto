package org.sanmibuh.tedee.lock.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.ID;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.NAME;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.snapshot;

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
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionRemoved;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class RemoveLockCronExpressionHandlerTest {

  private static final String WEEKDAYS_AT_22 = "0 0 22 * * MON-FRI";
  private static final String NIGHTLY = "0 30 23 * * *";

  @Mock LockRepository repository;

  @InjectMocks RemoveLockCronExpressionHandler sut;

  @Captor ArgumentCaptor<Lock> savedLock;

  @InjectSoftAssertions BDDSoftAssertions softly;

  private void givenLockWithCronExpressions(final String... expressions) {
    given(repository.get(new LockId(ID)))
        .willReturn(new Lock(snapshot(LockState.OPEN, expressions), DomainContextMother.context()));
  }

  @Test
  void should_removeCronExpression_whenExpressionExists() {
    givenLockWithCronExpressions(WEEKDAYS_AT_22, NIGHTLY);

    final var actual = sut.handle(new RemoveLockCronExpressionCommand(ID, WEEKDAYS_AT_22));

    verify(repository).save(savedLock.capture());
    then(actual).isSameAs(savedLock.getValue());
    final var expected = snapshot(LockState.OPEN, NIGHTLY);
    softly.then(actual.snapshot()).isEqualTo(expected);
    softly
        .then(actual.domainEvents())
        .containsExactly(
            new LockCronExpressionRemoved(
                DomainContextMother.metadata(), ID, NAME, WEEKDAYS_AT_22));
  }

  @Test
  void should_keepCronExpressions_whenExpressionIsAbsent() {
    givenLockWithCronExpressions(NIGHTLY);

    sut.handle(new RemoveLockCronExpressionCommand(ID, WEEKDAYS_AT_22));

    verify(repository).save(savedLock.capture());
    final var actual = savedLock.getValue();
    final var expected = snapshot(LockState.OPEN, NIGHTLY);
    softly.then(actual.snapshot()).isEqualTo(expected);
    softly.then(actual.domainEvents()).isEmpty();
  }
}
