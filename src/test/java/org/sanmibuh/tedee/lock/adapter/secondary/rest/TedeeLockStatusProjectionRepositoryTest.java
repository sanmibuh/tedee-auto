package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.lock.domain.vo.LockState;
import org.sanmibuh.tedee.lock.projection.status.ImmutableLockStatusProjection;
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
                ImmutableLockView.builder()
                    .id(42)
                    .name("Front door")
                    .state(LockState.CLOSED)
                    .connected(true)
                    .batteryLevel(85)
                    .build(),
                ImmutableLockView.builder()
                    .id(7)
                    .name("Back door")
                    .state(LockState.UNKNOWN)
                    .build()));

    final var actual = sut.findAll();

    then(actual)
        .containsExactly(
            ImmutableLockStatusProjection.builder()
                .id(42)
                .name("Front door")
                .state("closed")
                .connected(true)
                .battery(new BatteryStatus(85, "high"))
                .build(),
            ImmutableLockStatusProjection.builder()
                .id(7)
                .name("Back door")
                .state("unknown")
                .build());
  }
}
