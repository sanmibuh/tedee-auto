package org.sanmibuh.tedee.bridge.domain.event;

import java.net.URI;
import org.sanmibuh.ddd.domain.EventMetadata;

public record BridgeCallbackAdded(EventMetadata metadata, URI callbackUrl) implements BridgeEvent {}
