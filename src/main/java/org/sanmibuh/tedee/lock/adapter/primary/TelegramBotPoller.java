package org.sanmibuh.tedee.lock.adapter.primary;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
final class TelegramBotPoller {

  private final TelegramBotGateway gateway;
  private final TelegramScheduleBot bot;

  void poll() {
    // No-op
  }
}
