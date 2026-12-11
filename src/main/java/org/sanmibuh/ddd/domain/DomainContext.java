package org.sanmibuh.ddd.domain;

import java.time.Clock;

public record DomainContext(IdGenerator ids, Clock clock, ActorProvider actor) {}
