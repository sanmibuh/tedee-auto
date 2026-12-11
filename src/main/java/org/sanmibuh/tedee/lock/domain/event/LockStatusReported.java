package org.sanmibuh.tedee.lock.domain.event;

import org.sanmibuh.tedee.lock.domain.vo.LockJamStatus;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

public record LockStatusReported(
    Integer aggregateId, String name, LockState state, LockJamStatus jamStatus)
    implements LockEvent {}
