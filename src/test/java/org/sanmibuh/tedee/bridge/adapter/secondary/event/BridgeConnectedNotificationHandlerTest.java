package org.sanmibuh.tedee.bridge.adapter.secondary.event;

import static org.mockito.BDDMockito.then;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.framework.bot.telegram.DeviceDisconnectionAlertManager;
import org.sanmibuh.tedee.bridge.domain.event.BridgeConnected;
import org.sanmibuh.tedee.bridge.domain.vo.BridgeId;

@ExtendWith(MockitoExtension.class)
class BridgeConnectedNotificationHandlerTest {

  @Mock DeviceDisconnectionAlertManager alertManager;

  @Test
  void should_resolveDisconnectionAlert_whenBridgeConnects() {
    final var sut =
        new BridgeConnectedNotificationHandler(alertManager, localizedMessages(Locale.ENGLISH));

    sut.handle(new BridgeConnected(DomainContextFixture.metadata()));

    then(alertManager).should().onConnected(BridgeId.SINGLETON, "Bridge is connected");
  }
}
