package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import org.jspecify.annotations.Nullable;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

public record LockView(
    int id,
    String name,
    LockState state,
    @Nullable Boolean connected,
    @Nullable Integer batteryLevel) {

  public LockView(final int id, final String name, final LockState state) {
    this(id, name, state, null, null);
  }
}
