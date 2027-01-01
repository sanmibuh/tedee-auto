package org.sanmibuh.ddd.adapter.outbox;

import java.time.Clock;
import java.util.List;
import javax.sql.DataSource;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties(OutboxDispatchProperties.class)
public class OutboxDispatchConfiguration {

  @Bean
  OutboxEventStore outboxEventStore(final DataSource dataSource) {
    return new JdbcOutboxEventStore(dataSource);
  }

  @Bean
  OutboxDispatcher outboxDispatcher(
      final OutboxEventStore store,
      @Qualifier("outboxEventTypes") final List<Class<? extends DomainEvent<?>>> eventTypes,
      final JsonMapper jsonMapper,
      final ListableBeanFactory beanFactory,
      final PlatformTransactionManager transactionManager,
      final Clock clock,
      final OutboxDispatchProperties properties) {
    return new OutboxDispatcher(
        store,
        new EventTypeResolver(eventTypes),
        new EventPayloadMapper(jsonMapper),
        new EventSubscriberResolver(beanFactory),
        new TransactionTemplate(transactionManager),
        clock,
        new OutboxBackoff(properties.retryDelay(), properties.maxRetryDelay()));
  }

  @Bean
  OutboxWorker outboxWorker(
      final OutboxEventStore store,
      final OutboxDispatcher dispatcher,
      final Clock clock,
      final OutboxDispatchProperties properties) {
    return new OutboxWorker(
        store,
        dispatcher,
        clock,
        properties.batchSize(),
        properties.concurrency(),
        properties.shutdownTimeout());
  }

  @Bean
  OutboxPostCommitSignal outboxPostCommitSignal(final OutboxWorker worker) {
    return new OutboxPostCommitSignal(worker);
  }

  @Bean
  OutboxPoller outboxPoller(
      final TaskScheduler taskScheduler,
      final OutboxWorker worker,
      final OutboxDispatchProperties properties) {
    return new OutboxPoller(taskScheduler, worker, properties.pollInterval());
  }
}
