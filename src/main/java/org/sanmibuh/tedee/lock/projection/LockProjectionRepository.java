package org.sanmibuh.tedee.lock.projection;

import java.util.List;
import org.sanmibuh.tedee.lock.domain.vo.LockId;

public interface LockProjectionRepository {

  LockProjection get(LockId lockId);

  List<LockProjection> findAll();
}
