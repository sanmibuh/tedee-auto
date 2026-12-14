package org.sanmibuh.testing;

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

  public static JsonMapper jsonMapper() {
    return JSON_MAPPER;
  }

  @SneakyThrows
  private static String read(final Class<?> eventType) {
    final var resource = "/event-payloads/" + eventType.getName().replace('.', '/') + ".json";
    try (final var stream = EventPayloadFixture.class.getResourceAsStream(resource)) {
      if (stream == null) {
        throw new IllegalStateException(
            "Missing event payload fixture for %s: expected %s"
                .formatted(eventType.getName(), resource));
      }
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
