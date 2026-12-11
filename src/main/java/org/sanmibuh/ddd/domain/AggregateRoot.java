package org.sanmibuh.ddd.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class AggregateRoot<
        I extends AggregateRootId<T>, T, S extends EntitySnapshot<T>, E extends DomainEvent<T>>
    extends Entity<I, T, S> {

  private final List<E> domainEvents = new ArrayList<>();

  protected AggregateRoot(final I id) {
    super(id);
  }

  protected final void recordEvent(final E event) {
    domainEvents.add(event);
  }

  public final List<E> domainEvents() {
    return Collections.unmodifiableList(domainEvents);
  }
}
