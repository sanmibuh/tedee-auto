package org.sanmibuh.tedee.lock.domain.event;

import org.sanmibuh.ddd.domain.EventMetadata;

public record LockCronExpressionRemoved(
    EventMetadata metadata, Integer aggregateId, String name, String cronExpression)
    implements LockEvent {}
