package org.sanmibuh.ddd.adapter.outbox;

import java.time.Clock;
import java.util.List;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties(OutboxDispatchProperties.class)
public class OutboxDispatchConfiguration {

  private static final String LOCK_TABLE = "outbox_lock";

  @Bean
  OutboxEventStore outboxEventStore(final DataSource dataSource) {
    return new JdbcOutboxEventStore(dataSource);
  }

  @Bean
  LockProvider outboxLockProvider(final JdbcTemplate jdbcTemplate) {
    return new JdbcTemplateLockProvider(
        JdbcTemplateLockProvider.Configuration.builder()
            .withJdbcTemplate(jdbcTemplate)
            .withTableName(LOCK_TABLE)
            .usingDbTime()
            .build());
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
      final LockProvider lockProvider,
      final OutboxDispatcher dispatcher,
      final Clock clock,
      final OutboxDispatchProperties properties) {
    return new OutboxWorker(
        store,
        lockProvider,
        dispatcher,
        clock,
        properties.batchSize(),
        properties.concurrency(),
        properties.lockLease());
  }

  @Bean
  OutboxPostCommitSignal outboxPostCommitSignal(final OutboxWorker worker) {
    return new OutboxPostCommitSignal(Thread::startVirtualThread, worker);
  }

  @Bean
  OutboxPoller outboxPoller(
      final TaskScheduler taskScheduler,
      final OutboxWorker worker,
      final OutboxDispatchProperties properties) {
    return new OutboxPoller(taskScheduler, worker, properties.pollInterval());
  }
}
