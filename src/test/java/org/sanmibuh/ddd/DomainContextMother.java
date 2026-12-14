package org.sanmibuh.ddd;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.experimental.UtilityClass;
import org.sanmibuh.ddd.domain.DomainContext;
import org.sanmibuh.ddd.domain.EventMetadata;

@UtilityClass
public final class DomainContextMother {

  public static final Instant NOW = Instant.parse("2026-12-11T10:15:30Z");
  public static final String ACTOR = "tester";
  public static final UUID EVENT_ID = new UUID(0, 1);

  public static DomainContext context() {
    return new DomainContext(() -> EVENT_ID, Clock.fixed(NOW, ZoneOffset.UTC), () -> ACTOR);
  }

  public static EventMetadata metadata() {
    return new EventMetadata(EVENT_ID, NOW, ACTOR);
  }
}
