package org.sanmibuh.framework.i18n;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.MessageSource;

class I18nAutoConfigurationTest {

  private final I18nAutoConfiguration sut = new I18nAutoConfiguration();

  @Test
  void should_createLocalizedMessages_whenConfigured() {
    final var localizedMessages =
        sut.localizedMessages(mock(MessageSource.class), new WebProperties());

    then(localizedMessages).isNotNull();
  }
}
