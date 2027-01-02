package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OutboxBackoffTest {

  private final OutboxBackoff sut =
      new OutboxBackoff(Duration.ofSeconds(30), Duration.ofMinutes(10));

  @ParameterizedTest
  @CsvSource({"0, 30", "1, 60", "2, 120", "3, 240", "4, 480", "5, 600", "6, 600", "1000, 600"})
  void should_doubleDelayUntilMaximum_whenAttemptsAccumulate(
      final int previousAttempts, final long expectedSeconds) {
    final var actual = sut.delayAfter(previousAttempts);

    then(actual).isEqualTo(Duration.ofSeconds(expectedSeconds));
  }

  @ParameterizedTest
  @CsvSource({"0", "3"})
  void should_capAtMaximum_whenInitialDelayExceedsIt(final int previousAttempts) {
    final var capped = new OutboxBackoff(Duration.ofMinutes(20), Duration.ofMinutes(10));

    final var actual = capped.delayAfter(previousAttempts);

    then(actual).isEqualTo(Duration.ofMinutes(10));
  }
}
