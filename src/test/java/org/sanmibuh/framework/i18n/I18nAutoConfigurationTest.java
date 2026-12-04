package org.sanmibuh.framework.i18n;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class I18nAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  MessageSourceAutoConfiguration.class, I18nAutoConfiguration.class));

  @Test
  void should_registerLocalizedMessages_whenConfigurationIsLoaded() {
    runner.run(context -> then(context).hasSingleBean(LocalizedMessages.class));
  }
}
