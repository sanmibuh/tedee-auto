package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import java.util.Optional;
import org.immutables.value.Value;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

@Value.Immutable
public interface LockView {

  int id();

  String name();

  LockState state();

  Optional<Boolean> connected();

  Optional<Integer> batteryLevel();
}
