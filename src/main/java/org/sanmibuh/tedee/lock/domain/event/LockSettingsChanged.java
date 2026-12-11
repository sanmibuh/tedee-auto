package org.sanmibuh.tedee.lock.domain.event;

public record LockSettingsChanged(int deviceId, String name) implements LockEvent {}
