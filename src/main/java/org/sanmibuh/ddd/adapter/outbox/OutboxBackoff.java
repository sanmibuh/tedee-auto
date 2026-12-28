package org.sanmibuh.ddd.adapter.outbox;

import java.time.Duration;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class OutboxBackoff {

  private final Duration initialDelay;
  private final Duration maxDelay;

  Duration delayAfter(final int previousAttempts) {
    return Duration.ZERO;
  }
}
