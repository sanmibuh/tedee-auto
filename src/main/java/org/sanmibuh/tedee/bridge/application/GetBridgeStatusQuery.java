package org.sanmibuh.tedee.bridge.application;

import org.sanmibuh.ddd.port.Query;
import org.sanmibuh.tedee.bridge.projection.status.BridgeStatusProjection;

public record GetBridgeStatusQuery() implements Query<BridgeStatusProjection> {}
