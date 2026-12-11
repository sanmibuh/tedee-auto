package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;

class EventSubscriptionMetadataTest {

  private final DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

  @Test
  void should_findSubscriber_whenHandlerIsNotInstantiated() {
    final var definition = new RootBeanDefinition(StubEventHandler.class);
    definition.setInstanceSupplier(() -> {
      throw new AssertionError("Handler must not be instantiated");
    });
    beanFactory.registerBeanDefinition("stubEventHandler", definition);
    final var sut = new EventSubscriptionMetadata(beanFactory);

    then(sut.hasSubscribers(StubEvent.class)).isTrue();
  }

  @Test
  void should_notFindSubscriber_whenHandlerSubscribesToAnotherEvent() {
    beanFactory.registerBeanDefinition(
        "stubEventHandler", new RootBeanDefinition(StubEventHandler.class));
    final var sut = new EventSubscriptionMetadata(beanFactory);

    then(sut.hasSubscribers(AnotherEvent.class)).isFalse();
  }

  record StubEvent() implements DomainEvent {}

  record AnotherEvent() implements DomainEvent {}

  static final class StubEventHandler implements DomainEventHandler<StubEvent> {

    @Override
    public void handle(final StubEvent event) {
      // No-op
    }
  }
}
