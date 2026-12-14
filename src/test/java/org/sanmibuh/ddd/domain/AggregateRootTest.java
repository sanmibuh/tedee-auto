package org.sanmibuh.ddd.domain;

import static org.assertj.core.api.BDDAssertions.then;

import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.DomainContextFixture;

@ExtendWith(SoftAssertionsExtension.class)
class AggregateRootTest {

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private final TestAggregate sut = new TestAggregate(new TestId(42));

  @Test
  void should_exposeItsId_whenConstructedWithAnId() {
    then(sut.id()).isEqualTo(new TestId(42));
  }

  @Test
  void should_exposeRecordedEvents_whenEventsAreRecordedInOrder() {
    final var first = new TestEvent(DomainContextFixture.metadata(), 42);
    final var second = new TestEvent(DomainContextFixture.metadata(), 42);

    sut.emit(first);
    sut.emit(second);

    then(sut.domainEvents()).containsExactly(first, second);
  }

  @Test
  void should_exposeUnmodifiableEvents_whenExposingDomainEvents() {
    then(sut.domainEvents()).isUnmodifiable();
  }

  @Test
  void should_generateEventMetadata_whenRequestingNewMetadata() {
    final var metadata = sut.metadata();

    softly.then(metadata.eventId()).isEqualTo(DomainContextFixture.EVENT_ID);
    softly.then(metadata.occurredAt()).isEqualTo(DomainContextFixture.NOW);
    softly.then(metadata.triggeredBy()).isEqualTo(DomainContextFixture.ACTOR);
  }

  @Test
  void should_beEqualIgnoringEvents_whenSameTypeAndSameId() {
    final var other = new TestAggregate(new TestId(42));
    other.emit(new TestEvent(DomainContextFixture.metadata(), 42));

    softly.then(sut).isEqualTo(other);
    softly.then(sut).hasSameHashCodeAs(other);
    // Pins the exact hash value only to kill PIT's primitive-returns mutant (return 0) on hashCode;
    // the behavioural contract above is what actually matters.
    softly.then(sut.hashCode()).isEqualTo(new TestId(42).hashCode());
  }

  @Test
  void should_notBeEqual_whenSameTypeButDifferentId() {
    then(sut).isNotEqualTo(new TestAggregate(new TestId(7)));
  }

  @Test
  void should_notBeEqual_whenDifferentTypeButSameId() {
    then(sut).isNotEqualTo(new OtherAggregate(new TestId(42)));
  }

  private static final class TestAggregate
      extends AggregateRoot<TestId, Integer, TestSnapshot, TestEvent> {
    TestAggregate(final TestId id) {
      super(id, DomainContextFixture.context());
    }

    void emit(final TestEvent event) {
      recordEvent(event);
    }

    EventMetadata metadata() {
      return newEventMetadata();
    }

    @Override
    public TestSnapshot snapshot() {
      return new TestSnapshot(id().value());
    }
  }

  private static final class OtherAggregate
      extends AggregateRoot<TestId, Integer, OtherSnapshot, TestEvent> {
    OtherAggregate(final TestId id) {
      super(id, DomainContextFixture.context());
    }

    @Override
    public OtherSnapshot snapshot() {
      return new OtherSnapshot(id().value());
    }
  }

  private record TestSnapshot(Integer id) implements EntitySnapshot<Integer> {}

  private record OtherSnapshot(Integer id) implements EntitySnapshot<Integer> {}

  private record TestId(Integer value) implements AggregateRootId<Integer> {}

  private record TestEvent(EventMetadata metadata, Integer aggregateId)
      implements DomainEvent<Integer> {}
}
