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
class GetAllLocksHandlerTest {

  @Mock LockCronProjectionRepository repository;

  @InjectMocks GetAllLocksHandler sut;

  @Test
  void should_returnAllLockCronProjections_whenGettingAllLocks() {
    final var expected =
        List.of(
            new LockCronProjection(42, "Front door", List.of("0 30 23 * * *")),
            new LockCronProjection(7, "Back door", List.of()));
    given(repository.findAll()).willReturn(expected);

    final var actual = sut.handle(new GetAllLocksQuery());

    then(actual).isEqualTo(expected);
  }
}
