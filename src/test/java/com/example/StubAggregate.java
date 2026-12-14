package com.example;

import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.EntitySnapshot;

public final class StubAggregate
    extends AggregateRoot<
        StubAggregate.StubId, Integer, StubAggregate.StubSnapshot, TestDomainEvent> {

  public StubAggregate() {
    super(new StubId(1), DomainContextFixture.context());
  }

  @Override
  public StubSnapshot snapshot() {
    return new StubSnapshot(id().value());
  }

  public record StubId(Integer value) implements AggregateRootId<Integer> {}

  public record StubSnapshot(Integer id) implements EntitySnapshot<Integer> {}
}
