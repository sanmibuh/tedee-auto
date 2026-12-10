package org.sanmibuh.tedee.bridge.domain.exception;

import org.sanmibuh.ddd.domain.IntegrationException;

public final class BridgeOperationFailedException extends IntegrationException {

  public BridgeOperationFailedException() {
    super("Bridge operation failed");
  }

  public BridgeOperationFailedException(final Throwable cause) {
    super("Bridge operation failed", cause);
  }
}
