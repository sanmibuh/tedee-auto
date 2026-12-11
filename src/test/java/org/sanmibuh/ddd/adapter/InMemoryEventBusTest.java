package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;

import nl.altindag.log.LogCaptor;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.domain.DomainEvent;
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

    sut.publish(new StubEvent());

    then(handler.handled).isTrue();
  }

  @Test
  void should_deliverEvent_whenMultipleHandlersAreRegisteredForSameEventType() {
    final var handler1 = new StubEventHandler();
    final var handler2 = new StubEventHandler();
    beanFactory.registerSingleton("handler1", handler1);
    beanFactory.registerSingleton("handler2", handler2);

    sut.publish(new StubEvent());

    softly.then(handler1.handled).isTrue();
    softly.then(handler2.handled).isTrue();
  }

  @Test
  void should_deliverEvent_whenHandlerIsRegisteredInParentBeanFactory() {
    final var parent = new DefaultListableBeanFactory();
    final var handler = new StubEventHandler();
    parent.registerSingleton("handler", handler);
    beanFactory.setParentBeanFactory(parent);

    sut.publish(new StubEvent());

    then(handler.handled).isTrue();
  }

  @Test
  void should_warn_whenEventHasNoHandlerAndIsNotOptedOut() {
    try (final var logCaptor = LogCaptor.forClass(InMemoryEventBus.class)) {
      sut.publish(new StubEvent());

      then(logCaptor.getWarnLogs()).singleElement(STRING).contains(StubEvent.class.getName());
    }
  }

  @Test
  void should_notWarn_whenEventHasNoHandlerButIsOptedOut() {
    try (final var logCaptor = LogCaptor.forClass(InMemoryEventBus.class)) {
      sut.publish(new OptedOutEvent());

      then(logCaptor.getWarnLogs()).isEmpty();
    }
  }

  @Test
  void should_logDispatchedEvent_whenPublished() {
    final var event = new StubEvent();
    beanFactory.registerSingleton("handler", new StubEventHandler());

    try (final var logCaptor = LogCaptor.forClass(InMemoryEventBus.class)) {
      sut.publish(event);

      then(logCaptor.getInfoLogs()).containsExactly("Dispatching domain event %s".formatted(event));
    }
  }

  record StubEvent() implements DomainEvent {}

  @NoSubscribersRequired
  record OptedOutEvent() implements DomainEvent {}

  static class StubEventHandler implements DomainEventHandler<StubEvent> {

    boolean handled;

    @Override
    public void handle(final StubEvent event) {
      handled = true;
    }
  }
}
