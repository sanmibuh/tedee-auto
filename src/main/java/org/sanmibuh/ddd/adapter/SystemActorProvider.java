package org.sanmibuh.ddd.adapter;

import org.sanmibuh.ddd.domain.ActorProvider;

final class SystemActorProvider implements ActorProvider {

  private static final String SYSTEM_ACTOR = "system";

  @Override
  public String triggeredBy() {
    return SYSTEM_ACTOR;
  }
}
