package org.sanmibuh.tedee.lock.domain.event;

import org.sanmibuh.ddd.domain.DomainEvent;

public record LockCronExpressionAdded(int deviceId, String name, String cronExpression)
    implements DomainEvent {}
