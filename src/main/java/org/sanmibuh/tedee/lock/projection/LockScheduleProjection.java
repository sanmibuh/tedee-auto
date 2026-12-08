package org.sanmibuh.tedee.lock.projection;

import java.util.List;

public record LockScheduleProjection(int id, List<String> cronExpressions) {

  public LockScheduleProjection {
    cronExpressions = List.copyOf(cronExpressions);
  }
}
