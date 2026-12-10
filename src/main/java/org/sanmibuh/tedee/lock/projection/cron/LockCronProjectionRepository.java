package org.sanmibuh.tedee.lock.projection.cron;

import java.util.List;

public interface LockCronProjectionRepository {

  LockCronProjection get(int deviceId);

  List<LockCronProjection> findAll();
}
