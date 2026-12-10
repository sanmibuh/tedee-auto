package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.lock.domain.vo.LockState;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection.BatteryStatus;

@ExtendWith(MockitoExtension.class)
class TedeeLockStatusProjectionRepositoryTest {

  @Mock LockGateway lockGateway;

  @InjectMocks TedeeLockStatusProjectionRepository sut;

  @Test
  void should_returnLockStatusProjections_whenFindingAllLockStatuses() {
    given(lockGateway.findAll())
        .willReturn(
            List.of(
                new LockView(42, "Front door", LockState.CLOSED, true, 85),
                new LockView(7, "Back door", LockState.UNKNOWN, null, null)));

    final var actual = sut.findAll();

    then(actual)
        .containsExactly(
            new LockStatusProjection(
                42,
                "Front door",
                "closed",
                Optional.of(true),
                Optional.of(new BatteryStatus(85, "high"))),
            new LockStatusProjection(
                7, "Back door", "unknown", Optional.empty(), Optional.empty()));
  }
}
