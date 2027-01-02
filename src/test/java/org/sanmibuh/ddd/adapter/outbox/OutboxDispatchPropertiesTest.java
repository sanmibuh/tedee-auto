package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import java.time.Duration;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

@ExtendWith(SoftAssertionsExtension.class)
class OutboxDispatchPropertiesTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
          .withUserConfiguration(EnableOutboxDispatchProperties.class);

  @InjectSoftAssertions BDDSoftAssertions softly;

  @Test
  void should_bindDefaults_whenNothingIsProvided() {
    runner.run(context -> {
      final var sut = context.getBean(OutboxDispatchProperties.class);

      softly.then(sut.pollInterval()).isEqualTo(Duration.ofSeconds(5));
      softly.then(sut.batchSize()).isEqualTo(10);
      softly.then(sut.concurrency()).isEqualTo(4);
      softly.then(sut.retryDelay()).isEqualTo(Duration.ofSeconds(30));
      softly.then(sut.maxRetryDelay()).isEqualTo(Duration.ofMinutes(15));
      softly.then(sut.shutdownTimeout()).isEqualTo(Duration.ofSeconds(30));
    });
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "poll-interval=0s",
        "poll-interval=-1s",
        "batch-size=0",
        "batch-size=-1",
        "concurrency=0",
        "concurrency=-1",
        "retry-delay=0s",
        "retry-delay=-1s",
        "max-retry-delay=0s",
        "max-retry-delay=-1s",
        "shutdown-timeout=0s",
        "shutdown-timeout=-1s"
      })
  void should_failStartup_whenPropertyIsNotPositive(final String property) {
    runner
        .withPropertyValues("sanmibuh.outbox.dispatch." + property)
        .run(context -> then(context).hasFailed());
  }

  @EnableConfigurationProperties(OutboxDispatchProperties.class)
  private static final class EnableOutboxDispatchProperties {}
}
