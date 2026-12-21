package org.sanmibuh.ddd.adapter.outbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

interface OutboxEventStore {

  void append(String aggregateType, String aggregateId, List<EventEnvelope> events);

  void recordAttempt(UUID eventId, Instant attemptedAt);

  void recordFailure(UUID eventId, Instant nextAttemptAt, Throwable failure);

  void archive(UUID eventId);
}
