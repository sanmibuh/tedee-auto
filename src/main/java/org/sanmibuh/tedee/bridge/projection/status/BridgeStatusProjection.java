package org.sanmibuh.tedee.bridge.projection.status;

import java.util.Optional;
import org.immutables.value.Value;

@Value.Immutable
public interface BridgeStatusProjection {

  Optional<Boolean> connected();
}
