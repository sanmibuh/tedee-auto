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
import org.sanmibuh.tedee.bridge.domain.event.BridgeDisconnected;
import org.sanmibuh.tedee.bridge.domain.vo.BridgeId;

@ExtendWith(MockitoExtension.class)
class BridgeDisconnectedNotificationHandlerTest {

  @Mock DeviceDisconnectionAlertManager alertManager;

  @Test
  void should_registerDisconnectionAlert_whenBridgeDisconnects() {
    final var sut =
        new BridgeDisconnectedNotificationHandler(alertManager, localizedMessages(Locale.ENGLISH));

    sut.handle(new BridgeDisconnected(DomainContextFixture.metadata()));

    then(alertManager).should().onDisconnected(BridgeId.SINGLETON, "Bridge is disconnected");
  }
}
