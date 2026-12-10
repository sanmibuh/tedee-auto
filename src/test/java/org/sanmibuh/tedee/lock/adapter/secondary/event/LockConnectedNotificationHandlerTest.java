package org.sanmibuh.tedee.lock.adapter.secondary.event;

import static org.mockito.BDDMockito.then;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.lock.domain.event.LockConnected;
import org.sanmibuh.tedee.notification.DeviceDisconnectionAlertManager;

@ExtendWith(MockitoExtension.class)
class LockConnectedNotificationHandlerTest {

  @Mock DeviceDisconnectionAlertManager alertManager;

  @Test
  void should_resolveDisconnectionAlert_whenHandlingConnectedLock() {
    final var sut =
        new LockConnectedNotificationHandler(alertManager, localizedMessages(Locale.ENGLISH));

    sut.handle(new LockConnected(42, "Front door"));

    then(alertManager).should().onConnected("lock:42", "Lock Front door is connected");
  }
}
