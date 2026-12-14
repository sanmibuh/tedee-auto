package org.sanmibuh.ddd;

import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;

public interface TestDomainEvent extends DomainEvent<Integer> {

  @Override
  default Integer aggregateId() {
    return 1;
  }

  @Override
  default EventMetadata metadata() {
    return DomainContextMother.metadata();
  }
}
