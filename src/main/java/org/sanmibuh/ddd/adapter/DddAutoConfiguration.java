package org.sanmibuh.ddd.adapter;

import java.time.Clock;
import java.util.List;
import org.sanmibuh.ddd.domain.DomainContext;
import org.sanmibuh.ddd.port.EventBus;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.ddd.port.QueryHandler;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@AutoConfiguration
@EnableTransactionManagement
public class DddAutoConfiguration {

  static final String IN_MEMORY_COMMAND_BUS_BEAN_NAME = "inMemoryCommandBus";
  static final String IN_MEMORY_COMMAND_BUS_MARKER =
      "org.sanmibuh.ddd.adapter.DddAutoConfiguration.inMemoryCommandBus";
  static final String TRANSACTIONAL_COMMAND_BUS_BEAN_NAME = "transactionalCommandBus";

  @Bean
  static BeanDefinitionRegistryPostProcessor domainEventHandlerRegistrar(
      final BeanFactory beanFactory) {
    return new DomainEventHandlerRegistrar(beanFactory);
  }

  @Bean
  static BeanDefinitionRegistryPostProcessor cqrsHandlerRegistrar(final BeanFactory beanFactory) {
    return new CQRSHandlerRegistrar(beanFactory);
  }

  @Bean
  static BeanDefinitionRegistryPostProcessor transactionalCommandBusRegistrar() {
    return new TransactionalCommandBusRegistrar();
  }

  @Bean
  @ConditionalOnMissingBean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  @ConditionalOnMissingBean
  public DomainContext domainContext(final Clock clock) {
    return new DomainContext(new UuidV7IdGenerator(), clock, new SystemActorProvider());
  }

  @Bean
  @ConditionalOnMissingBean(EventBus.class)
  public InMemoryEventBus eventBus(final ListableBeanFactory beanFactory) {
    return new InMemoryEventBus(new EventSubscriberResolver(beanFactory));
  }

  @Bean
  @ConditionalOnMissingBean(QueryBus.class)
  public InMemoryQueryBus queryBus(final List<QueryHandler<?, ?>> handlers) {
    return new InMemoryQueryBus(handlers);
  }
}
