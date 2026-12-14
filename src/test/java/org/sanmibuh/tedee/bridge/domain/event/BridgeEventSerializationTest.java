package org.sanmibuh.tedee.bridge.domain.event;

import static org.sanmibuh.ddd.event.EventSerializationVerifier.forPackage;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.EventMetadata;

class BridgeEventSerializationTest {

  private static final Instant OCCURRED_AT = Instant.parse("2026-12-11T10:15:30Z");

  @Test
  void should_serializeEveryBridgeEvent_whenRoundTrippingHistoricalPayloads() {
    forPackage("org.sanmibuh.tedee.bridge.domain.event")
        .expecting(
            BridgeCallbackAdded.class,
            () ->
                new BridgeCallbackAdded(
                    metadata(5), URI.create("https://automation.local/tedee/events")))
        .expecting(BridgeConnected.class, () -> new BridgeConnected(metadata(6)))
        .expecting(BridgeDisconnected.class, () -> new BridgeDisconnected(metadata(11)))
        .verify();
  }

  private static EventMetadata metadata(final int eventId) {
    return new EventMetadata(
        UUID.fromString("00000000-0000-0000-0000-%012d".formatted(eventId)), OCCURRED_AT, "system");
  }
}
