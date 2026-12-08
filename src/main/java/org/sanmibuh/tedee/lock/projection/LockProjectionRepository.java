package org.sanmibuh.tedee.lock.projection;

import java.util.List;

public interface LockProjectionRepository {

  LockProjection get(int deviceId);

  List<LockProjection> findAll();

  List<LockScheduleProjection> findAllSchedules();
}
