package org.sanmibuh.ddd;

import org.sanmibuh.ddd.domain.DomainEvent;

public interface TestDomainEvent extends DomainEvent<Integer> {

  @Override
  default Integer aggregateId() {
    return 1;
  }
}
