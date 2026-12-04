package org.sanmibuh.ddd.domain;

import java.util.List;
import lombok.Getter;

@Getter
public abstract class DomainException extends RuntimeException {

  private final String message;
  private final transient List<Object> args;

  protected DomainException(final String message, final Object... args) {
    super(message);
    this.message = message;
    this.args = List.of(args);
  }
}
