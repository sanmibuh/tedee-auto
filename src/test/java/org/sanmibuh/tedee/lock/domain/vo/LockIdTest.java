package org.sanmibuh.tedee.lock.domain.vo;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.tedee.lock.domain.exception.InvalidLockIdException;

class LockIdTest {

  @ParameterizedTest
  @ValueSource(ints = {0, -1, -100})
  void should_throwException_whenDeviceIdIsNotPositive(final int deviceId) {
    thenThrownBy(() -> new LockId(deviceId))
        .isInstanceOf(InvalidLockIdException.class)
        .hasMessage("lock.id.invalid")
        .hasFieldOrPropertyWithValue("args", List.of(deviceId));
  }
}
