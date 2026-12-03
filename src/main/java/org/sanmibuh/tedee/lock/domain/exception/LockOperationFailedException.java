package org.sanmibuh.tedee.lock.domain.exception;

import org.sanmibuh.ddd.domain.IntegrationException;

public final class LockOperationFailedException extends IntegrationException {

  public LockOperationFailedException(final Throwable cause) {
    super("Lock operation failed", cause);
  }
}
