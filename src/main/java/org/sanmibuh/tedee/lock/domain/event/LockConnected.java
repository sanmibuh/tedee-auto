package org.sanmibuh.tedee.lock.domain.event;

public record LockConnected(int deviceId, String name) implements LockEvent {}
