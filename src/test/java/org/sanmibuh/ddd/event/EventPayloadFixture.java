package org.sanmibuh.ddd.event;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import lombok.SneakyThrows;
import tools.jackson.databind.json.JsonMapper;

public final class EventPayloadFixture {

  private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

  private EventPayloadFixture() {}

  public static String rawPayload(final Class<?> eventType) {
    return read(eventType);
  }

  public static <E> E deserialize(final Class<E> eventType, final String payload) {
    return JSON_MAPPER.readValue(payload, eventType);
  }

  public static String serialize(final Object event) {
    return JSON_MAPPER.writeValueAsString(event);
  }

  @SneakyThrows
  private static String read(final Class<?> eventType) {
    final var resource = "/event-payloads/" + eventType.getName().replace('.', '/') + ".json";
    final var stream = open(resource, eventType);
    try (stream) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static InputStream open(final String resource, final Class<?> eventType) {
    final var stream = EventPayloadFixture.class.getResourceAsStream(resource);
    if (stream == null) {
      throw new IllegalStateException(
          "Missing event payload fixture for %s: expected %s"
              .formatted(eventType.getName(), resource));
    }
    return stream;
  }
}
