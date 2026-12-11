package org.sanmibuh.tedee.lock.domain.event;

public record LockCronExpressionAdded(Integer aggregateId, String name, String cronExpression)
    implements LockEvent {}
