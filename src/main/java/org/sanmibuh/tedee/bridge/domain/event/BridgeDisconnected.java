package org.sanmibuh.tedee.bridge.domain.event;

import org.sanmibuh.ddd.domain.EventMetadata;

public record BridgeDisconnected(EventMetadata metadata) implements BridgeEvent {}
