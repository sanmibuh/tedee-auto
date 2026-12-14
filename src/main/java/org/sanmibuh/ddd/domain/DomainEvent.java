package org.sanmibuh.ddd.domain;

public interface DomainEvent<T> {

  T aggregateId();

  EventMetadata metadata();
}
