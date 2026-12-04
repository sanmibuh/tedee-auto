package org.sanmibuh.tedee.lock.projection;

import java.util.List;

public record LockProjection(int id, String name, List<String> cronExpressions) {

  public LockProjection {
    cronExpressions = List.copyOf(cronExpressions);
  }
}
