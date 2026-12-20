package org.sanmibuh.tedee.lock.domain;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.DomainContext;
import org.sanmibuh.tedee.lock.domain.event.BatteryLevelReported;
import org.sanmibuh.tedee.lock.domain.event.BatteryLevelReported.BatteryStatus;
import org.sanmibuh.tedee.lock.domain.event.LockConnected;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionAdded;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionRemoved;
import org.sanmibuh.tedee.lock.domain.event.LockDisconnected;
import org.sanmibuh.tedee.lock.domain.event.LockEvent;
import org.sanmibuh.tedee.lock.domain.event.LockRequested;
import org.sanmibuh.tedee.lock.domain.event.LockSettingsChanged;
import org.sanmibuh.tedee.lock.domain.event.LockStatusReported;
import org.sanmibuh.tedee.lock.domain.exception.CronExpressionNotFoundException;
import org.sanmibuh.tedee.lock.domain.vo.BatteryIndicator;
import org.sanmibuh.tedee.lock.domain.vo.CronExpression;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.domain.vo.LockJamStatus;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

public final class Lock extends AggregateRoot<LockId, Integer, LockSnapshot, LockEvent> {

  private final String name;
  private final Set<CronExpression> cronExpressions;
  private LockState state;

  private Lock(
      final LockId id,
      final DomainContext context,
      final String name,
      final LockState state,
      final Set<CronExpression> cronExpressions) {
    super(id, context);
    this.name = name;
    this.state = state;
    this.cronExpressions = new LinkedHashSet<>(cronExpressions);
  }

  public Lock(final LockSnapshot snapshot, final DomainContext context) {
    this(
        new LockId(snapshot.id()),
        context,
        snapshot.name(),
        snapshot.state(),
        snapshot.cronExpressions().stream()
            .map(CronExpression::new)
            .collect(Collectors.toCollection(LinkedHashSet::new)));
  }

  @Override
  public LockSnapshot snapshot() {
    return new LockSnapshot(
        id().value(), name, state, cronExpressions.stream().map(CronExpression::value).toList());
  }

  public void lock() {
    if (state.isLocked()) {
      return;
    }
    state = LockState.CLOSING;
    recordEvent(new LockRequested(newEventMetadata(), id().value(), name));
  }

  public void addCronExpression(final CronExpression expression) {
    if (cronExpressions.add(expression)) {
      recordEvent(
          new LockCronExpressionAdded(newEventMetadata(), id().value(), name, expression.value()));
    }
  }

  public void removeCronExpression(final CronExpression expression) {
    if (cronExpressions.remove(expression)) {
      recordEvent(
          new LockCronExpressionRemoved(
              newEventMetadata(), id().value(), name, expression.value()));
    }
  }

  public void updateCronExpression(
      final CronExpression oldExpression, final CronExpression newExpression) {
    if (!cronExpressions.remove(oldExpression)) {
      throw new CronExpressionNotFoundException(oldExpression);
    }
    recordEvent(
        new LockCronExpressionRemoved(
            newEventMetadata(), id().value(), name, oldExpression.value()));
    addCronExpression(newExpression);
  }

  public void reportStatus(final LockState state, final LockJamStatus jamStatus) {
    recordEvent(new LockStatusReported(newEventMetadata(), id().value(), name, state, jamStatus));
  }

  public void reportConnected() {
    recordEvent(new LockConnected(newEventMetadata(), id().value(), name));
  }

  public void reportDisconnected() {
    recordEvent(new LockDisconnected(newEventMetadata(), id().value(), name));
  }

  public void reportSettingsChanged() {
    recordEvent(new LockSettingsChanged(newEventMetadata(), id().value(), name));
  }

  public void reportBatteryLevel(final BatteryIndicator indicator) {
    recordEvent(
        new BatteryLevelReported(
            newEventMetadata(),
            id().value(),
            name,
            new BatteryStatus(indicator.getLevel().value(), indicator.getCategory())));
  }
}
