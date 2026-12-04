package org.sanmibuh.tedee;

import java.util.Locale;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.support.ResourceBundleMessageSource;

public final class NotificationTestSupport {

  public static final Locale SPANISH = Locale.forLanguageTag("es");

  private NotificationTestSupport() {}

  public static LocalizedMessages localizedMessages(final Locale locale) {
    final var messages = new ResourceBundleMessageSource();
    messages.setBasename("messages");
    messages.setDefaultEncoding("UTF-8");
    messages.setFallbackToSystemLocale(false);
    final var webProperties = new WebProperties();
    webProperties.setLocale(locale);
    return new LocalizedMessages(messages, webProperties);
  }
}
