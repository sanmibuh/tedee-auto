package org.sanmibuh.tedee.lock.domain.exception;

import org.sanmibuh.ddd.domain.DomainException;
import org.sanmibuh.tedee.lock.domain.vo.CronExpression;

public final class CronExpressionNotFoundException extends DomainException {

  public CronExpressionNotFoundException(final CronExpression expression) {
    super("Cron expression not found: " + expression.value());
  }
}
