package org.sanmibuh.ddd.adapter.outbox;

import java.time.Duration;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class OutboxBackoff {

  private final Duration initialDelay;
  private final Duration maxDelay;

  Duration delayAfter(final int previousAttempts) {
    var delay = initialDelay;
    for (var attempt = 0; attempt < previousAttempts && delay.compareTo(maxDelay) < 0; attempt++) {
      delay = delay.multipliedBy(2);
    }
    return delay.compareTo(maxDelay) > 0 ? maxDelay : delay;
  }
}
