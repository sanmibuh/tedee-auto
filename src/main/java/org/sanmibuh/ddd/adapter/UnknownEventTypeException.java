package org.sanmibuh.ddd.adapter;

final class UnknownEventTypeException extends RuntimeException {

  UnknownEventTypeException(final String eventType) {
    super("Unknown domain event type: " + eventType);
  }
}
