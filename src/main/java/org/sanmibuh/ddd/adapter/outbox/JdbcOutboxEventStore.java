package org.sanmibuh.ddd.adapter.outbox;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.JdbcTransactionObjectSupport;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RequiredArgsConstructor
final class JdbcOutboxEventStore implements OutboxEventStore {

  private static final String SELECT_PENDING =
      """
      SELECT event_id, aggregate_type, aggregate_id, aggregate_position, attempt_count, event_type, payload
      FROM outbox_pending head
      """;

  private static final String ELIGIBLE_HEAD =
      """
      NOT EXISTS
        (SELECT 1 FROM outbox_pending earlier
         WHERE earlier.aggregate_type = head.aggregate_type
           AND earlier.aggregate_id = head.aggregate_id
           AND earlier.aggregate_position < head.aggregate_position)
      AND (head.next_attempt_at IS NULL OR head.next_attempt_at <= ?)
      """;

  private static final int MAX_ERROR_LENGTH = 1024;
  private static final Pattern ERROR_CONTROL_CHARACTERS =
      Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}]");
  private static final String ADVANCE_POSITION =
      """
      UPDATE outbox_sequence SET last_position = last_position + 1
      WHERE aggregate_type = ? AND aggregate_id = ?
      """;

  private static final RowMapper<PendingEvent> PENDING_EVENT_MAPPER =
      (row, rowNumber) ->
          new PendingEvent(
              row.getObject("event_id", UUID.class),
              row.getString("aggregate_type"),
              row.getString("aggregate_id"),
              row.getLong("aggregate_position"),
              row.getInt("attempt_count"),
              row.getString("event_type"),
              row.getString("payload"));

  private final DataSource dataSource;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void append(
      final String aggregateType, final String aggregateId, final List<EventEnvelope> events) {
    final var jdbc = jdbcForTransaction();
    for (final var event : events) {
      final var position = nextPosition(jdbc, aggregateType, aggregateId);
      jdbc.update(
          """
          INSERT INTO outbox_pending
            (event_id, event_type, aggregate_type, aggregate_id, aggregate_position, payload, created_at)
          VALUES (?, ?, ?, ?, ?, ? FORMAT JSON, ?)
          """,
          event.id(),
          event.eventType(),
          aggregateType,
          aggregateId,
          position,
          event.payload(),
          OffsetDateTime.now(ZoneOffset.UTC));
    }
  }

  @Override
  public List<PendingEvent> findDispatchable(final Instant now, final int limit) {
    return new JdbcTemplate(dataSource)
        .query(
            SELECT_PENDING
                + """
                WHERE
                """
                + ELIGIBLE_HEAD
                + """
                ORDER BY last_attempt_at NULLS FIRST, created_at, event_id
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """,
            PENDING_EVENT_MAPPER,
            now.atOffset(ZoneOffset.UTC),
            limit);
  }

  @Override
  public Optional<PendingEvent> findHead(
      final String aggregateType, final String aggregateId, final Instant now) {
    return new JdbcTemplate(dataSource)
            .query(
                SELECT_PENDING
                    + """
                    WHERE aggregate_type = ? AND aggregate_id = ? AND
                    """
                    + ELIGIBLE_HEAD,
                PENDING_EVENT_MAPPER,
                aggregateType,
                aggregateId,
                now.atOffset(ZoneOffset.UTC))
            .stream()
            .findFirst();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public boolean lockHead(final UUID eventId, final Instant now) {
    return !jdbcForTransaction()
        .queryForList(
            """
            SELECT event_id FROM outbox_pending head
            WHERE event_id = ? AND
            """
                + ELIGIBLE_HEAD
                + """
                FOR UPDATE SKIP LOCKED
                """,
            UUID.class,
            eventId,
            now.atOffset(ZoneOffset.UTC))
        .isEmpty();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public OptionalInt lockPendingAttemptCount(final UUID eventId) {
    return jdbcForTransaction()
        .queryForList(
            "SELECT attempt_count FROM outbox_pending WHERE event_id = ? FOR UPDATE",
            Integer.class,
            eventId)
        .stream()
        .mapToInt(Integer::intValue)
        .findFirst();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordAttempt(final UUID eventId, final Instant attemptedAt) {
    final var updated =
        jdbcForTransaction()
            .update(
                """
                UPDATE outbox_pending SET attempt_count = attempt_count + 1, last_attempt_at = ?
                WHERE event_id = ?
                """,
                attemptedAt.atOffset(ZoneOffset.UTC),
                eventId);
    requirePending(eventId, updated);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordFailure(
      final UUID eventId, final Instant nextAttemptAt, final Throwable failure) {
    final var summary =
        failure.getClass().getName()
            + Optional.ofNullable(failure.getMessage()).map(message -> ": " + message).orElse("");
    final var sanitizedSummary = ERROR_CONTROL_CHARACTERS.matcher(summary).replaceAll(" ");
    var end = Math.min(sanitizedSummary.length(), MAX_ERROR_LENGTH);
    if (Character.isHighSurrogate(sanitizedSummary.charAt(end - 1))) {
      end--;
    }
    final var updated =
        jdbcForTransaction()
            .update(
                """
                UPDATE outbox_pending SET next_attempt_at = ?, last_error = ?
                WHERE event_id = ?
                """,
                nextAttemptAt.atOffset(ZoneOffset.UTC),
                sanitizedSummary.substring(0, end),
                eventId);
    requirePending(eventId, updated);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void archive(final UUID eventId) {
    final var jdbc = jdbcForTransaction();
    // The row lock prevents attempt and failure updates from committing between copy and delete.
    jdbc.queryForList(
        "SELECT event_id FROM outbox_pending WHERE event_id = ? FOR UPDATE", UUID.class, eventId);
    copyToArchivePITEquivalent(jdbc, eventId);
    final var deleted = jdbc.update("DELETE FROM outbox_pending WHERE event_id = ?", eventId);
    requirePending(eventId, deleted);
  }

  private static void copyToArchivePITEquivalent(final JdbcTemplate jdbc, final UUID eventId) {
    final var archived =
        jdbc.update(
            """
            INSERT INTO outbox_archive
              (event_id, event_type, aggregate_type, aggregate_id, aggregate_position, payload, created_at,
               archived_at, attempt_count, last_attempt_at, last_error)
            SELECT event_id, event_type, aggregate_type, aggregate_id, aggregate_position, payload, created_at,
                   ?, attempt_count, last_attempt_at, last_error
            FROM outbox_pending WHERE event_id = ?
            """,
            OffsetDateTime.now(ZoneOffset.UTC),
            eventId);
    requirePending(eventId, archived);
  }

  private static void requirePending(final UUID eventId, final int affectedRows) {
    if (affectedRows == 0) {
      throw new IllegalStateException("Outbox event %s is not pending".formatted(eventId));
    }
  }

  private JdbcTemplate jdbcForTransaction() {
    if (!sharesTransactionConnection()) {
      throw new IllegalStateException("Outbox data source must participate in the transaction");
    }
    return new JdbcTemplate(dataSource);
  }

  private long nextPosition(
      final JdbcTemplate jdbc, final String aggregateType, final String aggregateId) {
    if (jdbc.update(ADVANCE_POSITION, aggregateType, aggregateId) == 0) {
      try {
        jdbc.update(
            """
            INSERT INTO outbox_sequence (aggregate_type, aggregate_id, last_position)
            VALUES (?, ?, 1)
            """,
            aggregateType,
            aggregateId);
        return 1;
      } catch (final DuplicateKeyException _) {
        // A competing transaction may have created the sequence while this insert waited.
        jdbc.update(ADVANCE_POSITION, aggregateType, aggregateId);
      }
    }
    return jdbc.queryForList(
            """
            SELECT last_position FROM outbox_sequence
            WHERE aggregate_type = ? AND aggregate_id = ?
            """,
            Long.class,
            aggregateType,
            aggregateId)
        .getFirst();
  }

  @SuppressWarnings("ReferenceEquality")
  private boolean sharesTransactionConnection() {
    return TransactionAspectSupport.currentTransactionStatus()
            instanceof DefaultTransactionStatus status
        && status.getTransaction() instanceof JdbcTransactionObjectSupport transaction
        && transaction.hasConnectionHolder()
        && transaction.getConnectionHolder()
            == TransactionSynchronizationManager.getResource(dataSource);
  }
}
