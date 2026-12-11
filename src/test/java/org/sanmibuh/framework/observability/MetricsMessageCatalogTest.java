package org.sanmibuh.framework.observability;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.List;
import java.util.Properties;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

@ExtendWith(SoftAssertionsExtension.class)
class MetricsMessageCatalogTest {

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @ParameterizedTest
  @ValueSource(strings = {"messages.properties", "messages_es.properties"})
  @SneakyThrows
  void should_defineMetricsMessagesAndArguments_whenCatalogIsLoaded(final String resource) {
    final var sut = new Properties();
    try (final var reader =
        new InputStreamReader(
            new ClassPathResource(resource).getInputStream(), StandardCharsets.UTF_8)) {
      sut.load(reader);
    }

    for (final var key :
        List.of(
            "metrics.command.description",
            "metrics.summary.empty",
            "metrics.summary.header",
            "metrics.summary.operation")) {
      softly.then(sut.getProperty(key)).as(key).isNotBlank();
    }
    final var operation =
        MessageFormat.format(
            sut.getProperty("metrics.summary.operation", ""),
            "integration-marker",
            "operation-marker",
            "attempts-marker",
            "retries-marker",
            "successes-marker",
            "transient-marker",
            "permanent-marker");
    softly
        .then(operation)
        .contains(
            "integration-marker",
            "operation-marker",
            "attempts-marker",
            "retries-marker",
            "successes-marker",
            "transient-marker",
            "permanent-marker");
  }
}
