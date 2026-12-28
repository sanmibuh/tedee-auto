package org.sanmibuh.ddd.adapter.outbox;

import java.util.UUID;

record PendingEvent(
    UUID id,
    String aggregateType,
    String aggregateId,
    long position,
    int attemptCount,
    String eventType,
    String payload) {}
