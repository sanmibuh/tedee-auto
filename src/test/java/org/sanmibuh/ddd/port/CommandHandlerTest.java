package org.sanmibuh.ddd.port;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.EntitySnapshot;

class CommandHandlerTest {

  @Test
  void should_returnRecordedEvents_whenHandleIsCalled() {
    final var sut = new StubCommandHandler();

    final var events = sut.handle(new StubCommand()).domainEvents();

    then(events).containsExactly(new StubEvent());
  }

  @Test
  void should_returnAggregate_whenCommandIsHandled() {
    final var sut = new StubCommandHandler();

    then(sut.handle(new StubCommand())).isInstanceOf(StubAggregate.class);
  }

  record StubCommand() implements Command {}

  record StubEvent() implements TestDomainEvent {}

  record StubId(Integer value) implements AggregateRootId<Integer> {}

  static final class StubAggregate
      extends AggregateRoot<StubId, Integer, StubSnapshot, TestDomainEvent> {

    StubAggregate() {
      super(new StubId(1), DomainContextFixture.context());
      recordEvent(new StubEvent());
    }

    @Override
    public StubSnapshot snapshot() {
      return new StubSnapshot(id().value());
    }
  }

  record StubSnapshot(Integer id) implements EntitySnapshot<Integer> {}

  static class StubCommandHandler extends CommandHandler<StubCommand, StubAggregate> {

    @Override
    protected StubAggregate execute(final StubCommand command) {
      return new StubAggregate();
    }
  }
}
