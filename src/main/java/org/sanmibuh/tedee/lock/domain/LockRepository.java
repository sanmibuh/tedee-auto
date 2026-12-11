package org.sanmibuh.tedee.lock.domain;

import org.sanmibuh.ddd.port.Repository;
import org.sanmibuh.tedee.lock.domain.event.LockEvent;
import org.sanmibuh.tedee.lock.domain.vo.LockId;

public interface LockRepository
    extends Repository<Lock, LockId, Integer, LockSnapshot, LockEvent> {}
