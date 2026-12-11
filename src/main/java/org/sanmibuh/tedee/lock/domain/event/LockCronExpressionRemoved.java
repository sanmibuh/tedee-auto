package org.sanmibuh.tedee.lock.domain.event;

public record LockCronExpressionRemoved(int deviceId, String name, String cronExpression)
    implements LockEvent {}
