package org.sanmibuh.ddd.adapter;

import java.util.UUID;

record EventEnvelope(UUID id, String eventType, String payload) {}
