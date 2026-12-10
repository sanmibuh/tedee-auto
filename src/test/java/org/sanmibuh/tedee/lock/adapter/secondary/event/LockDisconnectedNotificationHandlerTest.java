package org.sanmibuh.tedee.lock.adapter.secondary.event;

import static org.mockito.BDDMockito.then;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.lock.domain.event.LockDisconnected;
import org.sanmibuh.tedee.notification.DeviceDisconnectionAlertManager;

@ExtendWith(MockitoExtension.class)
class LockDisconnectedNotificationHandlerTest {

  @Mock DeviceDisconnectionAlertManager alertManager;

  @Test
  void should_registerDisconnectionAlert_whenHandlingDisconnectedLock() {
    final var sut =
        new LockDisconnectedNotificationHandler(alertManager, localizedMessages(Locale.ENGLISH));

    sut.handle(new LockDisconnected(42, "Front door"));

    then(alertManager).should().onDisconnected("lock:42", "Lock Front door is disconnected");
  }
}
