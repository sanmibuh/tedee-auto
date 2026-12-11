package org.sanmibuh.tedee.bridge.domain;

import org.sanmibuh.ddd.port.Repository;
import org.sanmibuh.tedee.bridge.domain.event.BridgeEvent;
import org.sanmibuh.tedee.bridge.domain.vo.BridgeId;

public interface BridgeRepository
    extends Repository<Bridge, BridgeId, String, BridgeSnapshot, BridgeEvent> {}
