package org.sanmibuh.tedee.bridge.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.bridge.projection.status.BridgeStatusProjectionRepository;
import org.sanmibuh.tedee.bridge.projection.status.ImmutableBridgeStatusProjection;

@ExtendWith(MockitoExtension.class)
class GetBridgeStatusHandlerTest {

  @Mock BridgeStatusProjectionRepository repository;

  @InjectMocks GetBridgeStatusHandler sut;

  @Test
  void should_returnBridgeStatusProjection_whenGettingBridgeStatus() {
    final var expected = ImmutableBridgeStatusProjection.builder().connected(true).build();
    given(repository.get()).willReturn(expected);

    final var actual = sut.handle(new GetBridgeStatusQuery());

    then(actual).isEqualTo(expected);
  }
}
