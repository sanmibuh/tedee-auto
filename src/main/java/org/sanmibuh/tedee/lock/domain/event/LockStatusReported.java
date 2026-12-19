package org.sanmibuh.tedee.lock.domain.event;

import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.tedee.lock.domain.vo.LockJamStatus;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

public record LockStatusReported(
    EventMetadata metadata,
    Integer aggregateId,
    String name,
    LockState state,
    LockJamStatus jamStatus)
    implements LockEvent {}
