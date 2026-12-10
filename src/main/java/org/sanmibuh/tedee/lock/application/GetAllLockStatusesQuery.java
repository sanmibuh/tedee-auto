package org.sanmibuh.tedee.lock.application;

import java.util.List;
import org.sanmibuh.ddd.port.Query;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection;

public record GetAllLockStatusesQuery() implements Query<List<LockStatusProjection>> {}
