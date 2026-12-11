package org.sanmibuh.tedee.lock.domain.event;

public record LockRequested(Integer aggregateId, String name) implements LockEvent {}
