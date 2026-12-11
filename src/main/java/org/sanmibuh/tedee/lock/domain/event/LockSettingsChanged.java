package org.sanmibuh.tedee.lock.domain.event;

public record LockSettingsChanged(Integer aggregateId, String name) implements LockEvent {}
