package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;

class SystemActorProviderTest {

  private final SystemActorProvider sut = new SystemActorProvider();

  @Test
  void should_returnSystemTrigger_whenRequestingTriggeredBy() {
    then(sut.triggeredBy()).isEqualTo("system");
  }
}
