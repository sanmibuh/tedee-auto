package org.sanmibuh.ddd.adapter.outbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(SoftAssertionsExtension.class)
class OutboxDispatchConfigurationTest {

  private static final TaskScheduler SCHEDULER = mock(TaskScheduler.class);

  @InjectSoftAssertions BDDSoftAssertions softly;

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(Collaborators.class, OutboxDispatchConfiguration.class);

  @Test
  void should_registerDispatchComponents_whenCollaboratorsArePresent() {
    runner.run(context -> {
      softly.then(context.getBeanNamesForType(OutboxEventStore.class)).hasSize(1);
      softly.then(context.getBeanNamesForType(OutboxPostCommitSignal.class)).hasSize(1);
      softly.then(context.getBeanNamesForType(OutboxPoller.class)).hasSize(1);
      softly.then(context.getBeanNamesForType(LockProvider.class)).hasSize(1);
    });
  }

  @Test
  void should_pollAtConfiguredInterval_whenContextStarts() {
    runner
        .withPropertyValues("sanmibuh.outbox.dispatch.poll-interval=2s")
        .run(context ->
            verify(SCHEDULER)
                .scheduleWithFixedDelay(any(Runnable.class), eq(Duration.ofSeconds(2))));
  }

  @Configuration
  static class Collaborators {

    @Bean
    DataSource dataSource() {
      return new DriverManagerDataSource("jdbc:h2:mem:outbox-wiring");
    }

    @Bean
    PlatformTransactionManager transactionManager(final DataSource dataSource) {
      return new DataSourceTransactionManager(dataSource);
    }

    @Bean
    JdbcTemplate jdbcTemplate(final DataSource dataSource) {
      return new JdbcTemplate(dataSource);
    }

    @Bean
    Clock clock() {
      return Clock.systemUTC();
    }

    @Bean
    JsonMapper jsonMapper() {
      return JsonMapper.builder().build();
    }

    @Bean
    TaskScheduler taskScheduler() {
      return SCHEDULER;
    }

    @Bean
    List<Class<? extends DomainEvent<?>>> outboxEventTypes() {
      return List.of();
    }
  }
}
