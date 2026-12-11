package org.sanmibuh.tedee.bridge.domain.event;

import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.tedee.bridge.domain.vo.BridgeId;

public interface BridgeEvent extends DomainEvent<String> {

  @Override
  default String aggregateId() {
    return BridgeId.SINGLETON.value();
  }
}
