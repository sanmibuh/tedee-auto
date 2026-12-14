package org.sanmibuh.ddd;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.sanmibuh.ddd.domain.DomainContext;
import org.sanmibuh.ddd.domain.EventMetadata;

public final class DomainContextFixture {

  public static final Instant NOW = Instant.parse("2026-12-11T10:15:30Z");
  public static final String ACTOR = "tester";
  public static final UUID EVENT_ID = new UUID(0, 1);

  private DomainContextFixture() {}

  public static DomainContext context() {
    return new DomainContext(() -> EVENT_ID, Clock.fixed(NOW, ZoneOffset.UTC), () -> ACTOR);
  }

  public static DomainContext sequentialContext() {
    final var counter = new AtomicInteger();
    return new DomainContext(
        () -> new UUID(0, counter.incrementAndGet()),
        Clock.fixed(NOW, ZoneOffset.UTC),
        () -> ACTOR);
  }

  public static EventMetadata metadata() {
    return new EventMetadata(EVENT_ID, NOW, ACTOR);
  }
}
