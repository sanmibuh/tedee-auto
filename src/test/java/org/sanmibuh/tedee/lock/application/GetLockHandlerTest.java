package org.sanmibuh.tedee.lock.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjection;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjectionRepository;

@ExtendWith(MockitoExtension.class)
class GetLockHandlerTest {

  private static final int DEVICE_ID = 42;

  @Mock LockCronProjectionRepository repository;

  @InjectMocks GetLockHandler sut;

  @Test
  void should_returnLockCronProjection_whenGettingLock() {
    final var expected = new LockCronProjection(DEVICE_ID, "Front door", List.of("0 30 23 * * *"));
    given(repository.get(DEVICE_ID)).willReturn(expected);

    final var actual = sut.handle(new GetLockQuery(DEVICE_ID));

    then(actual).isEqualTo(expected);
  }
}
