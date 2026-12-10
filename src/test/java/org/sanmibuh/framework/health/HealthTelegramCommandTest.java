package org.sanmibuh.framework.health;

import static org.assertj.core.api.BDDAssertions.then;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.springframework.boot.actuate.endpoint.SecurityContext;
import org.springframework.boot.health.actuate.endpoint.AdditionalHealthEndpointPath;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.actuate.endpoint.HealthEndpointGroup;
import org.springframework.boot.health.actuate.endpoint.HealthEndpointGroups;
import org.springframework.boot.health.actuate.endpoint.HttpCodeStatusMapper;
import org.springframework.boot.health.actuate.endpoint.StatusAggregator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.registry.DefaultHealthContributorRegistry;
import org.springframework.boot.health.registry.HealthContributorRegistry;

@ExtendWith(SoftAssertionsExtension.class)
class HealthTelegramCommandTest {

  private static final Set<String> READINESS_MEMBERS =
      Set.of("readinessState", "db", "tedeeBridge", "telegram");

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private HealthContributorRegistry registry;
  private HealthTelegramCommand sut;

  @BeforeEach
  void setUp() {
    registry = new DefaultHealthContributorRegistry();
    registry.registerContributor("readinessState", (HealthIndicator) () -> Health.up().build());
    final var readinessGroup =
        new HealthEndpointGroup() {
          @Override
          public boolean isMember(final String name) {
            return READINESS_MEMBERS.contains(name);
          }

          @Override
          public boolean showComponents(final SecurityContext securityContext) {
            return true;
          }

          @Override
          public boolean showDetails(final SecurityContext securityContext) {
            return true;
          }

          @Override
          public StatusAggregator getStatusAggregator() {
            return StatusAggregator.getDefault();
          }

          @Override
          public HttpCodeStatusMapper getHttpCodeStatusMapper() {
            return HttpCodeStatusMapper.getDefault();
          }

          @Override
          public @Nullable AdditionalHealthEndpointPath getAdditionalPath() {
            return null;
          }
        };
    final var healthEndpoint =
        new HealthEndpoint(
            registry,
            null,
            HealthEndpointGroups.of(readinessGroup, Map.of("readiness", readinessGroup)),
            null);
    sut = new HealthTelegramCommand(healthEndpoint, localizedMessages(Locale.ENGLISH));
  }

  @Nested
  class Metadata {

    @Test
    void should_exposeHealthCommandNameAndLocalizedDescription_whenConfigured() {
      softly.then(sut.command()).isEqualTo("health");
      softly.then(sut.description()).isEqualTo("Inspect service and dependency health");
    }
  }

  @Nested
  class ExecutingCommand {

    @Test
    void should_returnHealthySummary_whenAllDependenciesAreUp() {
      registry.registerContributor("db", (HealthIndicator) () -> Health.up().build());
      registry.registerContributor("tedeeBridge", (HealthIndicator) () -> Health.up().build());
      registry.registerContributor("telegram", (HealthIndicator) () -> Health.up().build());

      final var outcome = sut.onCommand();

      then(outcome)
          .isEqualTo(
              new Reply(
                  """
                  🩺 Service health: ✅ Healthy
                  Database: ✅ Healthy
                  Tedee Bridge: ✅ Healthy
                  Telegram: ✅ Healthy\
                  """));
    }

    @Test
    void should_returnDegradedSummary_whenDependenciesAreOutOfService() {
      registry.registerContributor("db", (HealthIndicator) () -> Health.outOfService().build());
      registry.registerContributor(
          "tedeeBridge", (HealthIndicator) () -> Health.outOfService().build());
      registry.registerContributor(
          "telegram", (HealthIndicator) () -> Health.outOfService().build());

      final var outcome = sut.onCommand();

      then(outcome)
          .isEqualTo(
              new Reply(
                  """
                  🩺 Service health: ⚠️ Degraded
                  Database: ⚠️ Temporarily unavailable
                  Tedee Bridge: ⚠️ Temporarily unavailable
                  Telegram: ⚠️ Temporarily unavailable\
                  """));
    }

    @Test
    void should_returnUnhealthySummary_whenDependenciesAreDown() {
      registry.registerContributor("db", (HealthIndicator) () -> Health.down().build());
      registry.registerContributor("tedeeBridge", (HealthIndicator) () -> Health.down().build());
      registry.registerContributor("telegram", (HealthIndicator) () -> Health.down().build());

      final var outcome = sut.onCommand();

      then(outcome)
          .isEqualTo(
              new Reply(
                  """
                  🩺 Service health: ❌ Unhealthy
                  Database: ❌ Down
                  Tedee Bridge: ❌ Down
                  Telegram: ❌ Down\
                  """));
    }
  }
}
