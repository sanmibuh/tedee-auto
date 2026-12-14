package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.DomainContext;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EntitySnapshot;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.ddd.port.CommandHandler;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(SoftAssertionsExtension.class)
class DddAutoConfigurationTest {

  private final DddAutoConfiguration sut = new DddAutoConfiguration();
  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(DddAutoConfiguration.class));
  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_returnRegistrar_whenDomainEventHandlerRegistrarCalled() {
    then(DddAutoConfiguration.domainEventHandlerRegistrar(new DefaultListableBeanFactory()))
        .isInstanceOf(DomainEventHandlerRegistrar.class);
  }

  @Test
  void should_returnRegistrar_whenCqrsHandlerRegistrarCalled() {
    then(DddAutoConfiguration.cqrsHandlerRegistrar(new DefaultListableBeanFactory()))
        .isInstanceOf(CQRSHandlerRegistrar.class);
  }

  @Test
  void should_returnEventBus_whenBeanFactoryProvided() {
    then(sut.eventBus(new DefaultListableBeanFactory())).isInstanceOf(InMemoryEventBus.class);
  }

  @Test
  void should_registerDomainContext_whenNoClockBeanExists() {
    contextRunner.run(context -> then(context.getBean(DomainContext.class)).isNotNull());
  }

  @Test
  void should_useProvidedClock_whenClockBeanExists() {
    final var clock = Clock.fixed(Instant.parse("2026-12-11T10:15:30Z"), ZoneOffset.UTC);

    contextRunner
        .withBean(Clock.class, () -> clock)
        .run(context ->
            then(context.getBean(DomainContext.class).clock().instant())
                .isEqualTo(clock.instant()));
  }

  @Test
  void should_generateUuidV7Identifiers_whenDomainContextIsUsed() {
    contextRunner.run(context ->
        then(context.getBean(DomainContext.class).ids().nextId().version()).isEqualTo(7));
  }

  @Test
  void should_registerInMemoryCommandBus_whenCustomCommandBusMissing() {
    contextRunner.run(
        context -> then(context.getBean(CommandBus.class)).isInstanceOf(InMemoryCommandBus.class));
  }

  @Test
  void should_start_whenEventHandlerDependsOnCommandBus() {
    contextRunner
        .withUserConfiguration(CommandBusDependentEventHandlerConfiguration.class)
        .run(context -> then(context).hasNotFailed());
  }

  @Test
  void should_returnTransactionalCommandBus_whenTransactionManagerProvided() {
    contextRunner
        .withUserConfiguration(TransactionalConfiguration.class)
        .run(context -> {
          then(context.getBean(CommandBus.class)).isInstanceOf(TransactionalCommandBus.class);
          then(context.getBean("inMemoryCommandBus", CommandBus.class))
              .isInstanceOf(InMemoryCommandBus.class);
        });
  }

  @Test
  void should_notRegisterDefaultCommandBuses_whenCustomCommandBusProvided() {
    contextRunner
        .withUserConfiguration(CustomCommandBusConfiguration.class)
        .run(context -> {
          then(context).doesNotHaveBean(InMemoryCommandBus.class);
          then(context).doesNotHaveBean(TransactionalCommandBus.class);
        });
  }

  @Test
  void should_start_whenCustomCommandBusAndTransactionManagerProvided() {
    contextRunner
        .withUserConfiguration(
            CustomCommandBusConfiguration.class, TransactionalConfiguration.class)
        .run(context -> then(context).hasNotFailed());
  }

  @Test
  void should_notRegisterTransactionalCommandBus_whenCustomCommandBusUsesInMemoryName() {
    contextRunner
        .withUserConfiguration(
            SameNameCustomCommandBusConfiguration.class, TransactionalConfiguration.class)
        .run(context -> {
          then(context).doesNotHaveBean(TransactionalCommandBus.class);
          then(context.getBean(CommandBus.class)).isSameAs(context.getBean("inMemoryCommandBus"));
        });
  }

  @Test
  void should_notRegisterDefaultCommandBuses_whenParentContextProvidesCommandBus() {
    final var parentContext = new GenericApplicationContext();
    parentContext.registerBean(CommandBus.class, () -> mock(CommandBus.class));
    parentContext.refresh();

    contextRunner
        .withParent(parentContext)
        .run(context -> {
          then(context).doesNotHaveBean(InMemoryCommandBus.class);
          then(context).doesNotHaveBean(TransactionalCommandBus.class);
        });
  }

  @Test
  void should_startTransaction_whenCommandDispatched() {
    contextRunner
        .withUserConfiguration(TransactionalConfiguration.class, CommandHandlerConfiguration.class)
        .run(context -> {
          var transactionManager = context.getBean(TestTransactionManager.class);

          context.getBean(CommandBus.class).dispatch(new TestCommand());

          then(transactionManager.transactionBegun).isTrue();
        });
  }

  @Test
  void should_returnTransactionalCommandBus_whenTransactionManagerAutoConfiguredAfterDdd() {
    new ApplicationContextRunner()
        .withConfiguration(
            AutoConfigurations.of(
                DddAutoConfiguration.class, LateTransactionManagerAutoConfiguration.class))
        .run(context ->
            then(context.getBean(CommandBus.class)).isInstanceOf(TransactionalCommandBus.class));
  }

  @Test
  void should_startTransaction_whenTransactionManagerAutoConfiguredAfterDdd() {
    new ApplicationContextRunner()
        .withConfiguration(
            AutoConfigurations.of(
                DddAutoConfiguration.class, LateTransactionManagerAutoConfiguration.class))
        .withUserConfiguration(CommandHandlerConfiguration.class)
        .run(context -> {
          var transactionManager = context.getBean(TestTransactionManager.class);

          context.getBean(CommandBus.class).dispatch(new TestCommand());

          then(transactionManager.transactionBegun).isTrue();
        });
  }

  @Test
  void should_rollbackTransaction_whenEventHandlerThrows() {
    contextRunner
        .withUserConfiguration(
            TransactionalConfiguration.class,
            EventPublishingCommandHandlerConfiguration.class,
            FailingEventHandlerConfiguration.class)
        .run(context -> {
          var transactionManager = context.getBean(TestTransactionManager.class);

          thenThrownBy(
                  () -> context.getBean(CommandBus.class).dispatch(new EventPublishingCommand()))
              .isInstanceOf(IllegalStateException.class);

          softly.then(transactionManager.transactionBegun).isTrue();
          softly.then(transactionManager.transactionRolledBack).isTrue();
          softly.then(transactionManager.transactionCommitted).isFalse();
          softly.then(context.getBean(FailingEventHandler.class).transactionActive).isTrue();
        });
  }

  @Test
  void should_returnQueryBus_whenQueryHandlersProvided() {
    then(sut.queryBus(List.of())).isInstanceOf(InMemoryQueryBus.class);
  }

  @Configuration
  static class TransactionalConfiguration {

    @Bean
    PlatformTransactionManager transactionManager() {
      return new TestTransactionManager();
    }
  }

  @Configuration
  static class CustomCommandBusConfiguration {

    @Bean
    CommandBus commandBus() {
      return mock(CommandBus.class);
    }
  }

  @Configuration
  static class SameNameCustomCommandBusConfiguration {

    @Bean("inMemoryCommandBus")
    CommandBus commandBus() {
      return mock(CommandBus.class);
    }
  }

  @Configuration
  static class CommandHandlerConfiguration {

    @Bean
    CommandHandler<TestCommand, TestAggregate> commandHandler() {
      return new TestCommandHandler();
    }
  }

  @Configuration
  static class EventPublishingCommandHandlerConfiguration {

    @Bean
    CommandHandler<EventPublishingCommand, EventPublishingAggregate>
        eventPublishingCommandHandler() {
      return new EventPublishingCommandHandler();
    }
  }

  @Configuration
  static class FailingEventHandlerConfiguration {

    @Bean
    DomainEventHandler<TestEvent> failingEventHandler() {
      return new FailingEventHandler();
    }
  }

  @Configuration
  static class CommandBusDependentEventHandlerConfiguration {

    @Bean
    DomainEventHandler<TestEvent> commandBusDependentEventHandler(final CommandBus commandBus) {
      return event -> commandBus.dispatch(new TestCommand());
    }
  }

  @AutoConfiguration
  @AutoConfigureAfter(DddAutoConfiguration.class)
  static class LateTransactionManagerAutoConfiguration {

    @Bean
    PlatformTransactionManager lateTransactionManager() {
      return new TestTransactionManager();
    }
  }

  static final class TestTransactionManager extends AbstractPlatformTransactionManager {

    private boolean transactionBegun;
    private boolean transactionCommitted;
    private boolean transactionRolledBack;

    @Override
    protected Object doGetTransaction() {
      return new Object();
    }

    @Override
    protected void doBegin(final Object transaction, final TransactionDefinition definition) {
      transactionBegun = true;
    }

    @Override
    protected void doCommit(final DefaultTransactionStatus status) {
      transactionCommitted = true;
    }

    @Override
    protected void doRollback(final DefaultTransactionStatus status) {
      transactionRolledBack = true;
    }
  }

  record TestCommand() implements Command {}

  record EventPublishingCommand() implements Command {}

  record TestEvent(EventMetadata metadata, Integer aggregateId) implements DomainEvent<Integer> {}

  record TestAggregateId(Integer value) implements AggregateRootId<Integer> {}

  record TestAggregateSnapshot(Integer id) implements EntitySnapshot<Integer> {}

  static final class TestAggregate
      extends AggregateRoot<TestAggregateId, Integer, TestAggregateSnapshot, TestEvent> {

    TestAggregate() {
      super(new TestAggregateId(1), DomainContextFixture.context());
    }

    @Override
    public TestAggregateSnapshot snapshot() {
      return new TestAggregateSnapshot(id().value());
    }
  }

  static final class TestCommandHandler extends CommandHandler<TestCommand, TestAggregate> {

    @Override
    protected TestAggregate execute(final TestCommand command) {
      return new TestAggregate();
    }
  }

  static final class EventPublishingAggregate
      extends AggregateRoot<TestAggregateId, Integer, TestAggregateSnapshot, TestEvent> {

    EventPublishingAggregate() {
      super(new TestAggregateId(2), DomainContextFixture.context());
      recordEvent(new TestEvent(DomainContextFixture.metadata(), 2));
    }

    @Override
    public TestAggregateSnapshot snapshot() {
      return new TestAggregateSnapshot(id().value());
    }
  }

  static final class EventPublishingCommandHandler
      extends CommandHandler<EventPublishingCommand, EventPublishingAggregate> {

    @Override
    protected EventPublishingAggregate execute(final EventPublishingCommand command) {
      return new EventPublishingAggregate();
    }
  }

  static final class FailingEventHandler implements DomainEventHandler<TestEvent> {

    private boolean transactionActive;

    @Override
    public void handle(final TestEvent event) {
      transactionActive = TransactionSynchronizationManager.isActualTransactionActive();
      throw new IllegalStateException();
    }
  }
}
