package org.sanmibuh.ddd.port;

import org.sanmibuh.ddd.domain.AggregateRoot;

public abstract class CommandHandler<C extends Command, A extends AggregateRoot<?, ?, ?, ?>> {

  protected abstract A execute(C command);

  public final A handle(final C command) {
    return execute(command);
  }
}
