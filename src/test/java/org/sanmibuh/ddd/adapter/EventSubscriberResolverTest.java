package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;

import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.ddd.port.EventBus;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

class EventSubscriberResolverTest {

  @Test
  void should_resolveHandler_whenHandlerDependsOnCommandBus() {
    new ApplicationContextRunner()
        .withUserConfiguration(HandlerConfiguration.class)
        .run(context -> {
          final var sut = new EventSubscriberResolver(context.getBeanFactory());

          then(sut.handlersFor(new StubEvent()))
              .singleElement()
              .isInstanceOf(CommandDispatchingHandler.class);
        });
  }

  record StubEvent() implements TestDomainEvent {}

  record StubCommand() implements Command {}

  @RequiredArgsConstructor
  static final class CommandDispatchingHandler implements DomainEventHandler<StubEvent> {

    private final CommandBus commandBus;

    @Override
    public void handle(final StubEvent event) {
      commandBus.dispatch(new StubCommand());
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class HandlerConfiguration {

    @Bean
    EventBus eventBus(final ListableBeanFactory beanFactory) {
      final var metadata = new EventSubscriptionMetadata(beanFactory);
      final var validator = new EventSubscriptionValidator(metadata::hasSubscribers);
      validator.validate(new StubEvent());
      return aggregate -> aggregate.domainEvents().forEach(validator::validate);
    }

    @Bean
    CommandBus commandBus(final EventBus eventBus) {
      return mock(CommandBus.class);
    }

    @Bean
    @Lazy
    DomainEventHandler<StubEvent> eventHandler(final CommandBus commandBus) {
      return new CommandDispatchingHandler(commandBus);
    }
  }
}
