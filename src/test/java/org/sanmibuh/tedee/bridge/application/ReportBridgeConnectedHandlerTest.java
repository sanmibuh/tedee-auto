package org.sanmibuh.tedee.bridge.application;

import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.tedee.bridge.domain.event.BridgeConnected;

@ExtendWith(SoftAssertionsExtension.class)
class ReportBridgeConnectedHandlerTest {

  private final ReportBridgeConnectedHandler sut =
      new ReportBridgeConnectedHandler(DomainContextFixture.context());
  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_recordBridgeConnected_whenReportingConnectedBridge() {
    final var aggregate = sut.handle(new ReportBridgeConnectedCommand());
    final var events = aggregate.domainEvents();

    softly.then(events).containsExactly(new BridgeConnected(DomainContextFixture.metadata()));
    softly.then(events.getFirst().aggregateId()).isEqualTo(aggregate.id().value());
  }
}
