package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;

import com.tedee.bridge.client.model.BridgeDetails;
import com.tedee.bridge.client.model.BridgeDetails.IsConnectedEnum;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.bridge.projection.status.ImmutableBridgeStatusProjection;

@ExtendWith(MockitoExtension.class)
class TedeeBridgeStatusProjectionRepositoryTest {

  @Mock BridgeGateway bridgeGateway;

  @InjectMocks TedeeBridgeStatusProjectionRepository sut;

  static Stream<Arguments> bridgeStates() {
    return Stream.of(
        Arguments.of(IsConnectedEnum.NUMBER_1, Optional.of(true)),
        Arguments.of(IsConnectedEnum.NUMBER_0, Optional.of(false)),
        Arguments.of(null, Optional.empty()));
  }

  @ParameterizedTest
  @MethodSource("bridgeStates")
  void should_returnBridgeStatusProjection_whenGettingBridgeStatus(
      final IsConnectedEnum isConnected, final Optional<Boolean> expectedConnected) {
    given(bridgeGateway.getDetails()).willReturn(new BridgeDetails().isConnected(isConnected));

    final var actual = sut.get();

    then(actual)
        .isEqualTo(ImmutableBridgeStatusProjection.builder().connected(expectedConnected).build());
  }
}
