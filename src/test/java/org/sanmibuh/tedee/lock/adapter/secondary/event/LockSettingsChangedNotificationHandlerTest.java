package org.sanmibuh.tedee.lock.adapter.secondary.event;

import static org.mockito.BDDMockito.then;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.tedee.lock.domain.event.LockSettingsChanged;

@ExtendWith(MockitoExtension.class)
class LockSettingsChangedNotificationHandlerTest {

  @Mock Notifier notifier;

  @Test
  void should_notifySettingsChangedMessage_whenHandlingSettingsChangedLock() {
    final var sut =
        new LockSettingsChangedNotificationHandler(notifier, localizedMessages(Locale.ENGLISH));

    sut.handle(new LockSettingsChanged(DomainContextFixture.metadata(), 42, "Front door"));

    then(notifier).should().notify("Lock Front door settings changed");
  }
}
