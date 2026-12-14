package org.sanmibuh.tedee.lock.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.ID;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.NAME;
import static org.sanmibuh.tedee.lock.LockSnapshotMother.snapshot;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.DomainContextMother;
import org.sanmibuh.tedee.lock.domain.Lock;
import org.sanmibuh.tedee.lock.domain.LockRepository;
import org.sanmibuh.tedee.lock.domain.event.LockStatusReported;
import org.sanmibuh.tedee.lock.domain.exception.InvalidLockJamStatusException;
import org.sanmibuh.tedee.lock.domain.exception.InvalidLockStateException;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.domain.vo.LockJamStatus;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

@ExtendWith(MockitoExtension.class)
class ReportLockStatusHandlerTest {

  @Mock LockRepository repository;

  @InjectMocks ReportLockStatusHandler sut;

  @Captor ArgumentCaptor<Lock> savedLock;

  static Stream<Arguments> reportedStates() {
    return Stream.of(
        argumentSet("uncalibrated", 0, LockState.UNCALIBRATED),
        argumentSet("calibration", 1, LockState.CALIBRATION),
        argumentSet("open", 2, LockState.OPEN),
        argumentSet("partially open", 3, LockState.PARTIALLY_OPEN),
        argumentSet("opening", 4, LockState.OPENING),
        argumentSet("closing", 5, LockState.CLOSING),
        argumentSet("closed", 6, LockState.CLOSED),
        argumentSet("pull spring", 7, LockState.PULL_SPRING),
        argumentSet("pulling", 8, LockState.PULLING),
        argumentSet("unknown", 9, LockState.UNKNOWN),
        argumentSet("unpulling", 255, LockState.UNPULLING));
  }

  @ParameterizedTest
  @MethodSource("reportedStates")
  void should_recordLockStatusReported_whenReportingState(
      final int bridgeState, final LockState state) {
    given(repository.get(new LockId(ID)))
        .willReturn(new Lock(snapshot(LockState.OPEN), DomainContextMother.context()));

    final var actual = sut.handle(new ReportLockStatusCommand(ID, bridgeState, 0, 2));

    verify(repository).save(savedLock.capture());
    then(actual).isSameAs(savedLock.getValue());
    then(savedLock.getValue().domainEvents())
        .containsExactly(
            new LockStatusReported(
                DomainContextMother.metadata(), ID, NAME, state, LockJamStatus.NOT_JAMMED));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1})
  void should_recordLockStatusReported_whenReportingJammedState(final int jammed) {
    given(repository.get(new LockId(ID)))
        .willReturn(new Lock(snapshot(LockState.OPEN), DomainContextMother.context()));

    sut.handle(new ReportLockStatusCommand(ID, 6, jammed, 2));

    verify(repository).save(savedLock.capture());
    then(savedLock.getValue().domainEvents())
        .containsExactly(
            new LockStatusReported(
                DomainContextMother.metadata(),
                1,
                NAME,
                LockState.CLOSED,
                jammed == 1 ? LockJamStatus.JAMMED : LockJamStatus.NOT_JAMMED));
  }

  @Test
  void should_throwException_whenReportingUndocumentedState() {
    given(repository.get(new LockId(ID)))
        .willReturn(new Lock(snapshot(LockState.OPEN), DomainContextMother.context()));

    thenThrownBy(() -> sut.handle(new ReportLockStatusCommand(ID, 10, 0, 2)))
        .isInstanceOf(InvalidLockStateException.class)
        .hasMessage("lock.state.invalid")
        .hasFieldOrPropertyWithValue("args", List.of(10));
  }

  @Test
  void should_throwException_whenReportingUndocumentedJamStatus() {
    given(repository.get(new LockId(ID)))
        .willReturn(new Lock(snapshot(LockState.OPEN), DomainContextMother.context()));

    thenThrownBy(() -> sut.handle(new ReportLockStatusCommand(ID, 6, 2, 2)))
        .isInstanceOf(InvalidLockJamStatusException.class)
        .hasMessage("lock.jam_status.invalid")
        .hasFieldOrPropertyWithValue("args", List.of(2));
  }
}
