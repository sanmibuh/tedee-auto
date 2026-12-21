package org.sanmibuh.ddd.adapter.outbox;

import java.util.UUID;

record EventEnvelope(UUID id, String eventType, String payload) {}
