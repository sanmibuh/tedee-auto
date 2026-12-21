package org.sanmibuh.ddd.adapter.outbox;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;

final class DomainEventRuntimeHints implements RuntimeHintsRegistrar {

  private final BindingReflectionHintsRegistrar bindingRegistrar =
      new BindingReflectionHintsRegistrar();

  private final List<Class<? extends DomainEvent<?>>> eventTypes;

  DomainEventRuntimeHints(final List<Class<? extends DomainEvent<?>>> eventTypes) {
    this.eventTypes = List.copyOf(eventTypes);
  }

  @Override
  public void registerHints(final RuntimeHints hints, final @Nullable ClassLoader classLoader) {
    eventTypes.forEach(
        eventType -> bindingRegistrar.registerReflectionHints(hints.reflection(), eventType));
  }
}
