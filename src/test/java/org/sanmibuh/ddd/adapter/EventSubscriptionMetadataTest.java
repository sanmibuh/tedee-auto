package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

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

    then(sut.hasSubscribers(new StubEvent())).isTrue();
  }

  @Test
  void should_notFindSubscriber_whenHandlerSubscribesToAnotherEvent() {
    beanFactory.registerBeanDefinition(
        "stubEventHandler", new RootBeanDefinition(StubEventHandler.class));
    final var sut = new EventSubscriptionMetadata(beanFactory);

    then(sut.hasSubscribers(new AnotherEvent())).isFalse();
  }

  @Test
  void should_findSubscriber_whenBeanMethodDeclaresGenericHandler() {
    new ApplicationContextRunner()
        .withUserConfiguration(HandlerConfiguration.class)
        .run(context -> {
          final var sut = new EventSubscriptionMetadata(context.getBeanFactory());

          then(sut.hasSubscribers(new StubEvent())).isTrue();
        });
  }

  record StubEvent() implements TestDomainEvent {}

  record AnotherEvent() implements TestDomainEvent {}

  static final class StubEventHandler implements DomainEventHandler<StubEvent> {

    @Override
    public void handle(final StubEvent event) {
      // No-op
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class HandlerConfiguration {

    @Bean
    @Lazy
    DomainEventHandler<StubEvent> stubEventHandler() {
      throw new AssertionError("Handler must not be instantiated");
    }
  }
}
