package org.sanmibuh.tedee.lock.domain.event;

public record LockConnected(Integer aggregateId, String name) implements LockEvent {}
