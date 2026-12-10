package org.sanmibuh.tedee.bridge.domain.exception;

import org.sanmibuh.ddd.domain.TransientIntegrationException;

public final class BridgeTemporarilyUnavailableException extends TransientIntegrationException {

  public BridgeTemporarilyUnavailableException(final Throwable cause) {
    super("Bridge temporarily unavailable", cause);
  }
}
