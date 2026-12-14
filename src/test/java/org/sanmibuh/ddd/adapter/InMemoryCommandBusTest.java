package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import nl.altindag.log.LogCaptor;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EntitySnapshot;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.ddd.port.CommandHandler;
import org.sanmibuh.ddd.port.EventBus;

@ExtendWith(SoftAssertionsExtension.class)
class InMemoryCommandBusTest {

  private final EventBus eventBus = mock(EventBus.class);
  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_publishAggregate_whenHandlerRecordsEvents() {
    final var sut = new InMemoryCommandBus(List.of(new StubCommandHandler()), eventBus);
    final var aggregate = ArgumentCaptor.forClass(StubAggregate.class);

    sut.dispatch(new StubCommand(42));

    verify(eventBus).publish(aggregate.capture());
    softly.then(aggregate.getValue().getClass().getSimpleName()).isEqualTo("StubAggregate");
    softly.then(aggregate.getValue().id().value()).isEqualTo(42);
    softly
        .then(aggregate.getValue().domainEvents())
        .containsExactly(new StubEvent(1, 42), new StubEvent(2, 42));
  }

  @Test
  void should_notPublishAggregate_whenHandlerRecordsNoEvents() {
    final var sut = new InMemoryCommandBus(List.of(new EmptyCommandHandler()), eventBus);

    sut.dispatch(new EmptyCommand());

    verifyNoInteractions(eventBus);
  }

  @Test
  void should_throwHandlerNotFoundException_whenNoHandlerRegistered() {
    final var sut = new InMemoryCommandBus(List.of(), eventBus);

    thenThrownBy(() -> sut.dispatch(new StubCommand(42)))
        .isInstanceOf(HandlerNotFoundException.class)
        .hasMessageContaining(StubCommand.class.getName());
  }

  @Test
  void should_logDispatchedCommand_whenHandlerIsRegistered() {
    final var command = new StubCommand(42);
    final var sut = new InMemoryCommandBus(List.of(new StubCommandHandler()), eventBus);

    try (final var logCaptor = LogCaptor.forClass(InMemoryCommandBus.class)) {
      sut.dispatch(command);

      then(logCaptor.getInfoLogs()).containsExactly("Dispatching command %s".formatted(command));
    }
  }

  record StubCommand(int deviceId) implements Command {}

  record EmptyCommand() implements Command {}

  record StubEvent(int position, Integer aggregateId) implements DomainEvent<Integer> {

    @Override
    public EventMetadata metadata() {
      return DomainContextFixture.metadata();
    }
  }

  record StubId(Integer value) implements AggregateRootId<Integer> {}

  static final class StubAggregate
      extends AggregateRoot<StubId, Integer, StubSnapshot, DomainEvent<Integer>> {

    StubAggregate(final int id, final List<DomainEvent<Integer>> events) {
      super(new StubId(id), DomainContextFixture.context());
      events.forEach(this::recordEvent);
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
      return new StubAggregate(
          command.deviceId(),
          List.of(new StubEvent(1, command.deviceId()), new StubEvent(2, command.deviceId())));
    }
  }

  static class EmptyCommandHandler extends CommandHandler<EmptyCommand, StubAggregate> {

    @Override
    protected StubAggregate execute(final EmptyCommand command) {
      return new StubAggregate(1, List.of());
    }
  }
}
