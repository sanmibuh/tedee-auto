package org.sanmibuh.ddd.domain;

import java.time.Instant;
import java.util.UUID;

public record EventMetadata(UUID eventId, Instant occurredAt, String triggeredBy) {}
