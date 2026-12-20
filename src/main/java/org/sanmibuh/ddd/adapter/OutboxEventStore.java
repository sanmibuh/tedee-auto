package org.sanmibuh.ddd.adapter;

import java.util.List;

interface OutboxEventStore {

  void append(String aggregateType, String aggregateId, List<EventEnvelope> events);
}
