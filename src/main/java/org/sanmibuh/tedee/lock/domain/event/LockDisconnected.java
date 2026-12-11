package org.sanmibuh.tedee.lock.domain.event;

public record LockDisconnected(Integer aggregateId, String name) implements LockEvent {}
