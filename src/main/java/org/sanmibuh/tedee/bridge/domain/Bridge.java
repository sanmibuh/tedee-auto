package org.sanmibuh.tedee.bridge.domain;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.DomainContext;
import org.sanmibuh.tedee.bridge.domain.event.BridgeCallbackAdded;
import org.sanmibuh.tedee.bridge.domain.event.BridgeConnected;
import org.sanmibuh.tedee.bridge.domain.event.BridgeDisconnected;
import org.sanmibuh.tedee.bridge.domain.event.BridgeEvent;
import org.sanmibuh.tedee.bridge.domain.vo.BridgeId;

public final class Bridge extends AggregateRoot<BridgeId, String, BridgeSnapshot, BridgeEvent> {

  private final List<URI> callbacks = new ArrayList<>();

  private Bridge(final DomainContext context) {
    super(BridgeId.SINGLETON, context);
  }

  public Bridge(final BridgeSnapshot snapshot, final DomainContext context) {
    this(context);
    callbacks.addAll(snapshot.callbacks());
  }

  public static Bridge create(final DomainContext context) {
    return new Bridge(new BridgeSnapshot(BridgeId.SINGLETON.value(), List.of()), context);
  }

  @Override
  public BridgeSnapshot snapshot() {
    return new BridgeSnapshot(id().value(), callbacks);
  }

  public void reportConnected() {
    recordEvent(new BridgeConnected(newEventMetadata()));
  }

  public void reportDisconnected() {
    recordEvent(new BridgeDisconnected(newEventMetadata()));
  }

  public void addCallback(final URI callbackUrl) {
    if (!callbacks.contains(callbackUrl)) {
      callbacks.add(callbackUrl);
      recordEvent(new BridgeCallbackAdded(newEventMetadata(), callbackUrl));
    }
  }
}
