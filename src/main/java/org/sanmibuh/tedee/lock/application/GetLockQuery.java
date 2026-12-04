package org.sanmibuh.tedee.lock.application;

import org.sanmibuh.ddd.port.Query;
import org.sanmibuh.tedee.lock.projection.LockProjection;

public record GetLockQuery(int deviceId) implements Query<LockProjection> {}
