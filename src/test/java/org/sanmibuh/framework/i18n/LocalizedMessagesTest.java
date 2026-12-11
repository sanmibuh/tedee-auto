package org.sanmibuh.framework.i18n;

import static org.assertj.core.api.BDDAssertions.then;

import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainException;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.support.StaticMessageSource;

class LocalizedMessagesTest {

  private final StaticMessageSource messageSource = new StaticMessageSource();

  @BeforeEach
  void setUp() {
    messageSource.addMessage("greeting", Locale.ENGLISH, "Hello {0}");
    messageSource.addMessage("greeting", Locale.forLanguageTag("es"), "Hola {0}");
    messageSource.addMessage("error.invalid", Locale.ENGLISH, "Invalid value: {0}");
  }

  @Test
  void should_resolveEnglishMessage_whenWebLocaleIsNotConfigured() {
    final var sut = new LocalizedMessages(messageSource, new WebProperties());

    then(sut.get("greeting", "World")).isEqualTo("Hello World");
  }

  @Test
  void should_resolveConfiguredLocaleMessage_whenWebLocaleIsSet() {
    final var properties = new WebProperties();
    properties.setLocale(Locale.forLanguageTag("es"));
    final var sut = new LocalizedMessages(messageSource, properties);

    then(sut.get("greeting", "Mundo")).isEqualTo("Hola Mundo");
  }

  @Test
  void should_resolveDomainExceptionMessage_whenDomainExceptionIsGiven() {
    final var sut = new LocalizedMessages(messageSource, new WebProperties());

    then(sut.get(new StubDomainException("error.invalid", "bad"))).isEqualTo("Invalid value: bad");
  }

  private static final class StubDomainException extends DomainException {

    private StubDomainException(final String message, final Object... args) {
      super(message, args);
    }
  }
}
