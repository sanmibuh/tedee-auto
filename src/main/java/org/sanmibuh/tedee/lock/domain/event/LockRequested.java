package org.sanmibuh.tedee.lock.domain.event;

public record LockRequested(int deviceId, String name) implements LockEvent {}
