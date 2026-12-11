package org.sanmibuh.tedee.lock.domain.event;

public record LockDisconnected(int deviceId, String name) implements LockEvent {}
