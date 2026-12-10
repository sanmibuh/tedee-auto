package org.sanmibuh.framework.health;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;

class HealthAutoConfigurationTest {

  private final HealthAutoConfiguration sut = new HealthAutoConfiguration();

  @Test
  void should_createHealthTelegramCommand_whenConfigured() {
    final var command =
        sut.healthTelegramCommand(mock(HealthEndpoint.class), localizedMessages(Locale.ENGLISH));

    then(command).isNotNull();
  }
}
