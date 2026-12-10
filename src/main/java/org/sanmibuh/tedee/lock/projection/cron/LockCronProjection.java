package org.sanmibuh.tedee.lock.projection.cron;

import java.util.List;

public record LockCronProjection(int id, String name, List<String> cronExpressions) {

  public LockCronProjection {
    cronExpressions = List.copyOf(cronExpressions);
  }
}
