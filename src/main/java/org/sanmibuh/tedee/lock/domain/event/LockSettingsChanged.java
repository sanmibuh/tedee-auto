package org.sanmibuh.tedee.lock.domain.event;

import org.sanmibuh.ddd.domain.EventMetadata;

public record LockSettingsChanged(EventMetadata metadata, Integer aggregateId, String name)
    implements LockEvent {}
