package org.sanmibuh.tedee.lock.projection.status;

import java.util.List;

public interface LockStatusProjectionRepository {

  List<LockStatusProjection> findAll();
}
