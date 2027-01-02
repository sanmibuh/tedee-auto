package org.sanmibuh.ddd.adapter.outbox;

final class MissingEventHandlerException extends RuntimeException {

  MissingEventHandlerException(final String eventType) {
    super("No handler registered for domain event type: " + eventType);
  }
}
