package org.sanmibuh.tedee.lock.application;

import org.sanmibuh.ddd.port.Query;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjection;

public record GetLockQuery(int deviceId) implements Query<LockCronProjection> {}
