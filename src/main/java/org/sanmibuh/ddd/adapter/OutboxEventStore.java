package org.sanmibuh.ddd.adapter;

import java.util.List;
import java.util.UUID;

interface OutboxEventStore {

  void append(String aggregateType, String aggregateId, List<EventEnvelope> events);

  void archive(UUID eventId);
}
