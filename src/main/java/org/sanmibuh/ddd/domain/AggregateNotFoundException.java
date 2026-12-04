package org.sanmibuh.ddd.domain;

public final class AggregateNotFoundException extends DomainException {

  public AggregateNotFoundException(final AggregateRootId<?> id) {
    super("aggregate.not_found", id.getClass().getSimpleName(), id.value());
  }
}
