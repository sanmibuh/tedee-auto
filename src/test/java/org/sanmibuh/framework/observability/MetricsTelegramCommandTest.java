package org.sanmibuh.framework.observability;

import static org.assertj.core.api.BDDAssertions.then;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;

class MetricsTelegramCommandTest {

  private final MetricsTelegramCommand sut =
      new MetricsTelegramCommand(new SimpleMeterRegistry(), localizedMessages(Locale.ENGLISH));

  @Test
  void should_returnEmptySummary_whenNoIntegrationCallsAreRecorded() {
    then(sut.onCommand()).isEqualTo(new Reply("No integration calls have been recorded yet."));
  }
}
