package org.sanmibuh.ddd.adapter.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

interface OutboxEventStore {

  void append(String aggregateType, String aggregateId, List<EventEnvelope> events);

  List<PendingEvent> findDispatchable(Instant now, int limit);

  Optional<PendingEvent> findHead(String aggregateType, String aggregateId, Instant now);

  boolean lockHead(UUID eventId, Instant now);

  OptionalInt lockPendingAttemptCount(UUID eventId);

  void recordAttempt(UUID eventId, Instant attemptedAt);

  void recordFailure(UUID eventId, Instant nextAttemptAt, Throwable failure);

  void archive(UUID eventId);
}
