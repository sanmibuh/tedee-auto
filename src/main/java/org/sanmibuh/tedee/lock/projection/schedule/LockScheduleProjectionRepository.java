package org.sanmibuh.tedee.lock.projection.schedule;

import java.util.List;

public interface LockScheduleProjectionRepository {

  List<LockScheduleProjection> findAll();
}
