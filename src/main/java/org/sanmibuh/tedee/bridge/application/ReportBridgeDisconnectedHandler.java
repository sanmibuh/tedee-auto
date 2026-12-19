package org.sanmibuh.tedee.bridge.application;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.DomainContext;
import org.sanmibuh.ddd.port.CommandHandler;
import org.sanmibuh.tedee.bridge.domain.Bridge;

@RequiredArgsConstructor
public final class ReportBridgeDisconnectedHandler
    extends CommandHandler<ReportBridgeDisconnectedCommand, Bridge> {

  private final DomainContext context;

  @Override
  protected Bridge execute(final ReportBridgeDisconnectedCommand command) {
    final var bridge = Bridge.create(context);
    bridge.reportDisconnected();

    return bridge;
  }
}
