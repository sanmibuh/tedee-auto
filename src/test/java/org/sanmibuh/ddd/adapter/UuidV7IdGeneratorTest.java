package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;

class UuidV7IdGeneratorTest {

  private final UuidV7IdGenerator sut = new UuidV7IdGenerator();

  @Test
  void should_returnTimeOrderedUuid_whenGeneratingId() {
    then(sut.nextId().version()).isEqualTo(7);
  }

  @Test
  void should_returnAscendingIds_whenGeneratingConsecutiveIds() {
    then(sut.nextId()).isLessThan(sut.nextId());
  }
}
