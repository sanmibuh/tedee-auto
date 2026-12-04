package org.sanmibuh.framework.i18n;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.DomainException;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.MessageSource;

@RequiredArgsConstructor
public final class LocalizedMessages {

  private final MessageSource messages;
  private final WebProperties properties;

  public String get(final String code, final Object... args) {
    return messages.getMessage(code, args, locale());
  }

  public String get(final DomainException exception) {
    return get(exception.getMessage(), exception.getArgs().toArray());
  }

  private Locale locale() {
    final var locale = properties.getLocale();
    return locale == null ? Locale.ENGLISH : locale;
  }
}
