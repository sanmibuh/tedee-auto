package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import nl.altindag.log.LogCaptor;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EntitySnapshot;
import org.sanmibuh.ddd.domain.NoSubscribersRequired;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

@ExtendWith(SoftAssertionsExtension.class)
class InMemoryEventBusTest {

  private final DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
  private final InMemoryEventBus sut =
      new InMemoryEventBus(new EventSubscriberResolver(beanFactory));
  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_deliverEvent_whenSingleHandlerIsRegistered() {
    final var handler = new StubEventHandler();
    beanFactory.registerSingleton("handler", handler);

    sut.publish(new StubAggregate(new StubEvent(1)));

    then(handler.handled).containsExactly(new StubEvent(1));
  }

  @Test
  void should_deliverEvent_whenMultipleHandlersAreRegisteredForSameEventType() {
    final var handler1 = new StubEventHandler();
    final var handler2 = new StubEventHandler();
    beanFactory.registerSingleton("handler1", handler1);
    beanFactory.registerSingleton("handler2", handler2);

    sut.publish(new StubAggregate(new StubEvent(1)));

    softly.then(handler1.handled).containsExactly(new StubEvent(1));
    softly.then(handler2.handled).containsExactly(new StubEvent(1));
  }

  @Test
  void should_deliverEvent_whenHandlerIsRegisteredInParentBeanFactory() {
    final var parent = new DefaultListableBeanFactory();
    final var handler = new StubEventHandler();
    parent.registerSingleton("handler", handler);
    beanFactory.setParentBeanFactory(parent);

    sut.publish(new StubAggregate(new StubEvent(1)));

    then(handler.handled).containsExactly(new StubEvent(1));
  }

  @Test
  void should_deliverEventsInOrder_whenAggregateRecordsMultipleEvents() {
    final var handler = new StubEventHandler();
    beanFactory.registerSingleton("handler", handler);

    sut.publish(new StubAggregate(new StubEvent(1), new StubEvent(2)));

    then(handler.handled).containsExactly(new StubEvent(1), new StubEvent(2));
  }

  @Test
  void should_warn_whenEventHasNoHandlerAndIsNotOptedOut() {
    try (final var logCaptor = LogCaptor.forClass(InMemoryEventBus.class)) {
      sut.publish(new StubAggregate(new StubEvent(1)));

      then(logCaptor.getWarnLogs()).singleElement(STRING).contains(StubEvent.class.getName());
    }
  }

  @Test
  void should_notWarn_whenEventHasNoHandlerButIsOptedOut() {
    try (final var logCaptor = LogCaptor.forClass(InMemoryEventBus.class)) {
      sut.publish(new StubAggregate(new OptedOutEvent()));

      then(logCaptor.getWarnLogs()).isEmpty();
    }
  }

  @Test
  void should_logDispatchedEvent_whenPublished() {
    final var event = new StubEvent(1);
    beanFactory.registerSingleton("handler", new StubEventHandler());

    try (final var logCaptor = LogCaptor.forClass(InMemoryEventBus.class)) {
      sut.publish(new StubAggregate(event));

      then(logCaptor.getInfoLogs()).containsExactly("Dispatching domain event %s".formatted(event));
    }
  }

  record StubEvent(int position) implements TestDomainEvent {}

  @NoSubscribersRequired
  record OptedOutEvent() implements TestDomainEvent {}

  record StubId(Integer value) implements AggregateRootId<Integer> {}

  record StubSnapshot(Integer id) implements EntitySnapshot<Integer> {}

  static final class StubAggregate
      extends AggregateRoot<StubId, Integer, StubSnapshot, DomainEvent<Integer>> {

    @SafeVarargs
    StubAggregate(final DomainEvent<Integer>... events) {
      super(new StubId(1), DomainContextFixture.context());
      Arrays.stream(events).forEach(this::recordEvent);
    }

    @Override
    public StubSnapshot snapshot() {
      return new StubSnapshot(id().value());
    }
  }

  static class StubEventHandler implements DomainEventHandler<StubEvent> {

    private final List<StubEvent> handled = new ArrayList<>();

    @Override
    public void handle(final StubEvent event) {
      handled.add(event);
    }
  }
}
