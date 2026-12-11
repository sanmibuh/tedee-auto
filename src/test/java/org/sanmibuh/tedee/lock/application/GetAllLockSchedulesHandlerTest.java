package org.sanmibuh.tedee.lock.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.lock.projection.schedule.LockScheduleProjection;
import org.sanmibuh.tedee.lock.projection.schedule.LockScheduleProjectionRepository;

@ExtendWith(MockitoExtension.class)
class GetAllLockSchedulesHandlerTest {

  @Mock LockScheduleProjectionRepository repository;

  @InjectMocks GetAllLockSchedulesHandler sut;

  @Test
  void should_returnAllLockScheduleProjections_whenGettingAllLockSchedules() {
    final var expected =
        List.of(
            new LockScheduleProjection(42, List.of("0 30 23 * * *")),
            new LockScheduleProjection(7, List.of("0 0 22 * * MON-FRI", "0 30 23 * * *")));
    given(repository.findAll()).willReturn(expected);

    final var actual = sut.handle(new GetAllLockSchedulesQuery());

    then(actual).isEqualTo(expected);
  }
}
