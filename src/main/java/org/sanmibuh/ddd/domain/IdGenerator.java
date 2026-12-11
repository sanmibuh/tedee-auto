package org.sanmibuh.ddd.domain;

import java.util.UUID;

public interface IdGenerator {

  UUID nextId();
}
