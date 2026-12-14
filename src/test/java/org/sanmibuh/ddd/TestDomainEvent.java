package org.sanmibuh.ddd;

import java.time.Instant;
import java.util.UUID;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;

public interface TestDomainEvent extends DomainEvent<Integer> {

  EventMetadata METADATA =
      new EventMetadata(
          new UUID(0, 1), Instant.parse("2026-12-11T10:15:30Z"), DomainContextFixture.ACTOR);

  @Override
  default Integer aggregateId() {
    return 1;
  }

  @Override
  default EventMetadata metadata() {
    return METADATA;
  }
}
