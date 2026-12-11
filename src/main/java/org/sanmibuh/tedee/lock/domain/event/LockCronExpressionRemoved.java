package org.sanmibuh.tedee.lock.domain.event;

public record LockCronExpressionRemoved(Integer aggregateId, String name, String cronExpression)
    implements LockEvent {}
