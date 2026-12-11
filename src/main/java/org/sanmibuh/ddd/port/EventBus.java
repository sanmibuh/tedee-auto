package org.sanmibuh.ddd.port;

import org.sanmibuh.ddd.domain.AggregateRoot;

public interface EventBus {

  void publish(AggregateRoot<?, ?, ?, ?> aggregate);
}
