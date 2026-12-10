package org.sanmibuh.tedee.lock.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.lock.projection.status.ImmutableLockStatusProjection;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection.BatteryStatus;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjectionRepository;

@ExtendWith(MockitoExtension.class)
class GetAllLockStatusesHandlerTest {

  @Mock LockStatusProjectionRepository repository;

  @InjectMocks GetAllLockStatusesHandler sut;

  @Test
  void should_returnAllLockStatusProjections_whenGettingAllLockStatuses() {
    final List<LockStatusProjection> expected =
        List.of(
            ImmutableLockStatusProjection.builder()
                .id(42)
                .name("Front door")
                .state("closed")
                .connected(true)
                .battery(new BatteryStatus(90, "high"))
                .build());
    given(repository.findAll()).willReturn(expected);

    final var actual = sut.handle(new GetAllLockStatusesQuery());

    then(actual).isEqualTo(expected);
  }
}
