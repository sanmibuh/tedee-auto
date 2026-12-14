package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.port.EventBus;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class EventBusSelectionTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(DddAutoConfiguration.class));

  @Test
  void should_registerInMemoryEventBus_whenNoCustomEventBusExists() {
    contextRunner.run(
        context -> then(context.getBean(EventBus.class)).isInstanceOf(InMemoryEventBus.class));
  }

  @Test
  void should_useCustomEventBus_whenProvided() {
    contextRunner
        .withUserConfiguration(CustomEventBusConfiguration.class)
        .run(context -> then(context.getBean(EventBus.class)).isInstanceOf(CustomEventBus.class));
  }

  @Configuration
  static class CustomEventBusConfiguration {

    @Bean
    EventBus eventBus() {
      return mock(CustomEventBus.class);
    }
  }

  abstract static class CustomEventBus implements EventBus {}
}
