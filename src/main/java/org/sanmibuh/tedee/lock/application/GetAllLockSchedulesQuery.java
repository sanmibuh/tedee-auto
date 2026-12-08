package org.sanmibuh.tedee.lock.application;

import java.util.List;
import org.sanmibuh.ddd.port.Query;
import org.sanmibuh.tedee.lock.projection.LockScheduleProjection;

public record GetAllLockSchedulesQuery() implements Query<List<LockScheduleProjection>> {}
