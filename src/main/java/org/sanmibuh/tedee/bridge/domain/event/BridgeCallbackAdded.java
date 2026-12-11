package org.sanmibuh.tedee.bridge.domain.event;

import java.net.URI;

public record BridgeCallbackAdded(URI callbackUrl) implements BridgeEvent {}
