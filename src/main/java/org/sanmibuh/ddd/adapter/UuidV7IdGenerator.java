package org.sanmibuh.ddd.adapter;

import com.github.f4b6a3.uuid.UuidCreator;
import java.util.UUID;
import org.sanmibuh.ddd.domain.IdGenerator;

final class UuidV7IdGenerator implements IdGenerator {

  @Override
  public UUID nextId() {
    return UuidCreator.getTimeOrderedEpoch();
  }
}
