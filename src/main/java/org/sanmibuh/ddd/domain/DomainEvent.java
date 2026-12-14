package org.sanmibuh.ddd.domain;

import java.time.Instant;
import java.util.UUID;

public interface DomainEvent<T> {

  T aggregateId();

  EventMetadata metadata();

  default UUID eventId() {
    return metadata().eventId();
  }

  default Instant occurredAt() {
    return metadata().occurredAt();
  }

  default String triggeredBy() {
    return metadata().triggeredBy();
  }
}
