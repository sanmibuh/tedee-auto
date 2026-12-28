package org.sanmibuh.ddd.adapter.outbox;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.awaitility.Awaitility.await;

import java.io.BufferedReader;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(SoftAssertionsExtension.class)
class JdbcOutboxSharedDatabaseTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(15);
  private static final Duration MIN_OVERLAP = Duration.ofMillis(100);
  private static final String SESSION_PREFIX = "OUTBOX_SESSION:";

  @InjectSoftAssertions BDDSoftAssertions softly;

  @ParameterizedTest
  @CsvSource({"false, false", "false, true", "true, false", "true, true"})
  @SneakyThrows
  void should_preservePositions_whenIndependentProcessesPublishConcurrently(
      final boolean existingSequence, final boolean rollbackFirst) {
    try (final var database = TcpH2Server.start()) {
      final var url = database.url();
      final var previousEvent =
          new EventEnvelope(
              UUID.randomUUID(),
              "StubEvent.Previous",
              """
              {"value": 0}
              """);
      final var firstEvent =
          new EventEnvelope(
              UUID.randomUUID(),
              "StubEvent.First",
              """
              {"value": 1}
              """);
      final var secondEvent =
          new EventEnvelope(
              UUID.randomUUID(),
              "StubEvent.Second",
              """
              {"value": 2}
              """);
      final var expected = new ArrayList<PositionedEvent>();
      if (existingSequence) {
        expected.add(new PositionedEvent(previousEvent.id(), 1));
      }
      if (!rollbackFirst) {
        expected.add(new PositionedEvent(firstEvent.id(), expected.size() + 1));
      }
      expected.add(new PositionedEvent(secondEvent.id(), expected.size() + 1));

      // Keep the in-memory database alive while both processes connect.
      try (final var anchor = database.openConnection();
          final var firstContext = TcpH2Server.createContext(url)) {
        TcpH2Server.createOutboxSchema(anchor);
        final var sut = firstContext.getBean(OutboxEventStore.class);
        final var firstTransaction =
            new TransactionTemplate(firstContext.getBean(PlatformTransactionManager.class));
        if (existingSequence) {
          firstTransaction.executeWithoutResult(
              status -> sut.append("StubAggregate", "42", List.of(previousEvent)));
        }
        final var firstJdbc = firstContext.getBean(JdbcTemplate.class);
        final var firstAppended = new CompletableFuture<Void>();
        final var releaseFirst = new CompletableFuture<Void>();

        try (final var executor = Executors.newVirtualThreadPerTaskExecutor()) {
          final var firstCompletion =
              CompletableFuture.runAsync(
                  () ->
                      firstTransaction.executeWithoutResult(status -> {
                        sut.append("StubAggregate", "42", List.of(firstEvent));
                        firstAppended.complete(null);
                        releaseFirst.join();
                        if (rollbackFirst) {
                          status.setRollbackOnly();
                        }
                      }),
                  executor);
          try {
            firstAppended.get(TIMEOUT.toSeconds(), SECONDS);
            try (final var publisher = PublisherProcess.start(url, secondEvent.id(), executor)) {
              try {
                final var secondSessionId = publisher.sessionId();

                await()
                    .atMost(TIMEOUT)
                    .until(() ->
                        !publisher.isAlive()
                            || !firstJdbc
                                .queryForList(
                                    """
                                    SELECT SESSION_ID FROM INFORMATION_SCHEMA.SESSIONS
                                    WHERE SESSION_ID = ? AND EXECUTING_STATEMENT IS NOT NULL
                                      AND EXECUTING_STATEMENT_START <= DATEADD('MILLISECOND', ?, CURRENT_TIMESTAMP)
                                    """,
                                    Integer.class,
                                    secondSessionId,
                                    -MIN_OVERLAP.toMillis())
                                .isEmpty());
                softly.then(publisher.isAlive()).isTrue();
                releaseFirst.complete(null);
                firstCompletion.get(TIMEOUT.toSeconds(), SECONDS);
                final var exitCode = publisher.awaitExit();
                softly
                    .then(exitCode)
                    .as("Publisher output: %s", publisher.capturedOutput())
                    .isZero();
              } finally {
                releaseFirst.complete(null);
              }
            }
          } finally {
            releaseFirst.complete(null);
          }
        }

        final var actual =
            firstJdbc.query(
                """
                SELECT event_id, aggregate_position FROM outbox_pending
                WHERE aggregate_type = ? AND aggregate_id = ? ORDER BY aggregate_position
                """,
                (row, rowNumber) ->
                    new PositionedEvent(
                        row.getObject("event_id", UUID.class), row.getLong("aggregate_position")),
                "StubAggregate",
                "42");
        softly.then(actual).isEqualTo(expected);
      }
    }
  }

  @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
  private static final class PublisherProcess implements AutoCloseable {

    private final Process process;
    private final BufferedReader output;
    private final List<String> outputLines;
    private final CompletableFuture<Integer> session;
    private final CompletableFuture<Void> outputRead;

    @SneakyThrows
    static PublisherProcess start(final String url, final UUID eventId, final Executor executor) {
      final var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
      final var classPath =
          System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
      final var process =
          new ProcessBuilder(
                  java, "-cp", classPath, Publisher.class.getName(), url, eventId.toString())
              .redirectErrorStream(true)
              .start();
      try {
        final var output = process.inputReader();
        final var outputLines = new ArrayList<String>();
        final var session = new CompletableFuture<Integer>();
        final var outputRead =
            CompletableFuture.runAsync(
                    () ->
                        output
                            .lines()
                            .forEach(line -> {
                              outputLines.add(line);
                              if (line.startsWith(SESSION_PREFIX)) {
                                session.complete(
                                    Integer.parseInt(line.substring(SESSION_PREFIX.length())));
                              }
                            }),
                    executor)
                .whenComplete((ignored, failure) -> {
                  if (failure != null) {
                    session.completeExceptionally(failure);
                  } else {
                    session.completeExceptionally(
                        new IllegalStateException(
                            "Publisher did not announce a session: " + outputLines));
                  }
                });
        return new PublisherProcess(process, output, outputLines, session, outputRead);
      } catch (final RuntimeException exception) {
        process.destroyForcibly();
        process.onExit().get(TIMEOUT.toSeconds(), SECONDS);
        throw exception;
      }
    }

    @SneakyThrows
    int sessionId() {
      return session.get(TIMEOUT.toSeconds(), SECONDS);
    }

    boolean isAlive() {
      return process.isAlive();
    }

    @SneakyThrows
    int awaitExit() {
      final var exitCode = process.onExit().get(TIMEOUT.toSeconds(), SECONDS).exitValue();
      outputRead.get(TIMEOUT.toSeconds(), SECONDS);
      return exitCode;
    }

    List<String> capturedOutput() {
      return List.copyOf(outputLines);
    }

    @Override
    @SneakyThrows
    public void close() {
      if (process.isAlive()) {
        process.destroyForcibly();
        process.onExit().get(TIMEOUT.toSeconds(), SECONDS);
      }
      output.close();
    }
  }

  public static final class Publisher {

    public static void main(final String[] args) {
      try (final var context = TcpH2Server.createContext(args[0])) {
        final var sut = context.getBean(OutboxEventStore.class);
        final var jdbc = context.getBean(JdbcTemplate.class);
        final var transaction =
            new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        final var event =
            new EventEnvelope(
                UUID.fromString(args[1]),
                "StubEvent.Second",
                """
                {"value": 2}
                """);
        transaction.executeWithoutResult(status -> {
          final var sessionId = jdbc.queryForList("CALL SESSION_ID()", Integer.class).getFirst();
          System.out.println(SESSION_PREFIX + sessionId);
          System.out.flush();
          sut.append("StubAggregate", "42", List.of(event));
        });
      }
    }
  }

  record PositionedEvent(UUID id, long position) {}
}
