package org.sanmibuh.framework.health;

import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class HealthTelegramCommandTest {

  @Mock private HealthEndpoint healthEndpoint;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private HealthTelegramCommand sut;

  @BeforeEach
  void setUp() {
    sut = new HealthTelegramCommand(healthEndpoint, localizedMessages(Locale.ENGLISH));
  }

  @Test
  void should_exposeHealthCommandNameAndLocalizedDescription_whenConfigured() {
    softly.then(sut.command()).isEqualTo("health");
    softly.then(sut.description()).isEqualTo("Inspect service and dependency health");
  }
}
