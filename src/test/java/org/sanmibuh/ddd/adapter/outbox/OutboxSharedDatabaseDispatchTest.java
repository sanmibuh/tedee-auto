package org.sanmibuh.ddd.adapter.outbox;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.awaitility.Awaitility.await;
import static org.sanmibuh.ddd.adapter.outbox.OutboxTestHarness.TIMEOUT;

import java.nio.file.Path;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.h2.tools.Server;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(SoftAssertionsExtension.class)
class OutboxSharedDatabaseDispatchTest {

  private static final String READY = "READY";
  private static final String IN_HANDLER = "IN_HANDLER";
  private static final String PARENT = "parent";
  private static final String CHILD = "child";
  private static final Duration RETRY_DELAY = Duration.ofMillis(200);
  private static final Duration CHILD_POLL_PAUSE = Duration.ofMillis(10);

  @InjectSoftAssertions BDDSoftAssertions softly;

  @Test
  @SneakyThrows
  void should_deliverEachEventOnceInOrder_whenTwoInstancesShareTheDatabase() {
    final var server = Server.createTcpServer("-tcpPort", "0", "-ifNotExists").start();
    try {
      final var url =
          "jdbc:h2:tcp://127.0.0.1:%d/mem:%s;LOCK_TIMEOUT=30000"
              .formatted(server.getPort(), UUID.randomUUID());
      try (final var anchor = new DriverManagerDataSource(url, "sa", "").getConnection();
          final var context = createContext(url)) {
        createSchema(anchor);
        try (final var child = ChildInstance.start(url, false)) {
          child.awaitReady();
          final var harness = harness(context);
          final var ids =
              IntStream.range(0, 20).mapToObj(index -> harness.newAggregateId()).toList();
          ids.forEach(id -> harness.publish(id, 0, 1, 2, 3, 4));
          final var worker = worker(harness, context, PARENT);
          final var jdbc = context.getBean(JdbcTemplate.class);
          await().atMost(TIMEOUT).until(() -> count(jdbc, "SELECT COUNT(*) FROM delivery_log") > 0);

          harness.drainConcurrently(ids, List.of(worker));

          ids.forEach(id -> softly.then(sequencesOf(jdbc, id)).containsExactly(0, 1, 2, 3, 4));
          softly.then(count(jdbc, "SELECT COUNT(*) FROM delivery_log")).isEqualTo(100);
          softly
              .then(count(jdbc, "SELECT COUNT(*) FROM delivery_log WHERE instance = 'child'"))
              .isPositive();
        }
      }
    } finally {
      server.stop();
    }
  }

  @Test
  @SneakyThrows
  void should_recoverEvent_whenOtherInstanceIsKilledInsideHandler() {
    final var server = Server.createTcpServer("-tcpPort", "0", "-ifNotExists").start();
    try {
      final var url =
          "jdbc:h2:tcp://127.0.0.1:%d/mem:%s;LOCK_TIMEOUT=30000"
              .formatted(server.getPort(), UUID.randomUUID());
      try (final var anchor = new DriverManagerDataSource(url, "sa", "").getConnection();
          final var context = createContext(url)) {
        createSchema(anchor);
        try (final var child = ChildInstance.start(url, true)) {
          child.awaitReady();
          final var harness = harness(context);
          final var id = harness.newAggregateId();
          harness.publish(id, 0, 1);
          child.awaitInHandler();
          child.kill();
          final var worker = worker(harness, context, PARENT);

          harness.drainConcurrently(List.of(id), List.of(worker));

          final var jdbc = context.getBean(JdbcTemplate.class);
          softly.then(sequencesOf(jdbc, id)).containsExactly(0, 1);
          softly
              .then(count(jdbc, "SELECT COUNT(*) FROM delivery_log WHERE instance = 'child'"))
              .isZero();
        }
      }
    } finally {
      server.stop();
    }
  }

  @Test
  @SneakyThrows
  void should_skipAggregateAndProgressOthers_whenOtherInstanceIsInsideHandler() {
    final var server = Server.createTcpServer("-tcpPort", "0", "-ifNotExists").start();
    try {
      final var url =
          "jdbc:h2:tcp://127.0.0.1:%d/mem:%s;LOCK_TIMEOUT=30000"
              .formatted(server.getPort(), UUID.randomUUID());
      try (final var anchor = new DriverManagerDataSource(url, "sa", "").getConnection();
          final var context = createContext(url)) {
        createSchema(anchor);
        try (final var child = ChildInstance.start(url, true)) {
          child.awaitReady();
          final var harness = harness(context);
          final var blockedId = harness.newAggregateId();
          harness.publish(blockedId, 0, 1);
          child.awaitInHandler();
          final var independentId = harness.newAggregateId();
          harness.publish(independentId, 0);
          final var worker = worker(harness, context, PARENT);

          harness.drainConcurrently(List.of(independentId), List.of(worker));

          final var jdbc = context.getBean(JdbcTemplate.class);
          softly.then(sequencesOf(jdbc, independentId)).containsExactly(0);
          softly.then(sequencesOf(jdbc, blockedId)).isEmpty();
          softly.then(harness.pendingCount(List.of(blockedId))).isEqualTo(2);
        }
      }
    } finally {
      server.stop();
    }
  }

  private static void createSchema(final Connection anchor) {
    new ResourceDatabasePopulator(new ClassPathResource("schema/outbox.sql")).populate(anchor);
    new JdbcTemplate(new SingleConnectionDataSource(anchor, true))
        .execute(
            """
            CREATE TABLE delivery_log
            (
              id             BIGINT AUTO_INCREMENT PRIMARY KEY,
              aggregate_id   VARCHAR(64) NOT NULL,
              event_sequence INT         NOT NULL,
              instance       VARCHAR(16) NOT NULL
            )
            """);
  }

  private static OutboxTestHarness harness(final AnnotationConfigApplicationContext context) {
    return new OutboxTestHarness(
        context.getBean(OutboxEventStore.class),
        context.getBean(JdbcTemplate.class),
        context.getBean(PlatformTransactionManager.class));
  }

  private static OutboxWorker worker(
      final OutboxTestHarness harness,
      final AnnotationConfigApplicationContext context,
      final String instance) {
    return harness.newWorker(
        context.getBean(OutboxEventStore.class),
        RETRY_DELAY,
        new LoggingHandler(context.getBean(JdbcTemplate.class), instance, false));
  }

  private static AnnotationConfigApplicationContext createContext(final String url) {
    final var context = new AnnotationConfigApplicationContext();
    context.registerBean(DataSource.class, () -> new DriverManagerDataSource(url, "sa", ""));
    context.register(JdbcOutboxSharedDatabaseTest.JdbcConfiguration.class);
    context.refresh();
    return context;
  }

  private static List<Integer> sequencesOf(final JdbcTemplate jdbc, final String aggregateId) {
    return jdbc.queryForList(
        "SELECT event_sequence FROM delivery_log WHERE aggregate_id = ? ORDER BY id",
        Integer.class,
        aggregateId);
  }

  private static int count(final JdbcTemplate jdbc, final String sql) {
    return jdbc.queryForList(sql, Integer.class).getFirst();
  }

  @RequiredArgsConstructor
  private static final class LoggingHandler
      implements DomainEventHandler<OutboxTestHarness.StubEventOccurred> {

    private final JdbcTemplate jdbc;
    private final String instance;
    private final boolean blockOnFirstEvent;

    @Override
    @SneakyThrows
    public void handle(final OutboxTestHarness.StubEventOccurred event) {
      jdbc.update(
          "INSERT INTO delivery_log (aggregate_id, event_sequence, instance) VALUES (?, ?, ?)",
          event.aggregateId().toString(),
          event.sequence(),
          instance);
      if (blockOnFirstEvent && event.sequence() == 0) {
        System.out.println(IN_HANDLER);
        System.out.flush();
        Thread.currentThread().join();
      }
    }
  }

  private static final class ChildInstance implements AutoCloseable {

    private final Process process;
    private final CompletableFuture<Void> ready = new CompletableFuture<>();
    private final CompletableFuture<Void> inHandler = new CompletableFuture<>();
    private final List<String> output = new ArrayList<>();

    @SneakyThrows
    private ChildInstance(final String url, final boolean blockOnFirstEvent) {
      final var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
      final var classPath =
          System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
      process =
          new ProcessBuilder(
                  java,
                  "-cp",
                  classPath,
                  Instance.class.getName(),
                  url,
                  Boolean.toString(blockOnFirstEvent))
              .redirectErrorStream(true)
              .start();
      Thread.startVirtualThread(() -> process.inputReader().lines().forEach(this::onLine));
    }

    static ChildInstance start(final String url, final boolean blockOnFirstEvent) {
      return new ChildInstance(url, blockOnFirstEvent);
    }

    private void onLine(final String line) {
      output.add(line);
      if (READY.equals(line)) {
        ready.complete(null);
      } else if (IN_HANDLER.equals(line)) {
        inHandler.complete(null);
      }
    }

    @SneakyThrows
    void awaitReady() {
      await()
          .atMost(TIMEOUT)
          .alias("Child output: " + output)
          .until(() -> ready.isDone() || !process.isAlive());
      ready.get(1, SECONDS);
    }

    @SneakyThrows
    void awaitInHandler() {
      inHandler.get(TIMEOUT.toSeconds(), SECONDS);
    }

    @SneakyThrows
    void kill() {
      process.destroyForcibly();
      process.onExit().get(TIMEOUT.toSeconds(), SECONDS);
    }

    @Override
    @SneakyThrows
    public void close() {
      if (process.isAlive()) {
        kill();
      }
    }
  }

  public static final class Instance {

    public static void main(final String[] args) {
      final var blockOnFirstEvent = Boolean.parseBoolean(args[1]);
      try (final var context = createContext(args[0])) {
        final var harness = harness(context);
        final var jdbc = context.getBean(JdbcTemplate.class);
        final var worker =
            harness.newWorker(
                context.getBean(OutboxEventStore.class),
                RETRY_DELAY,
                new LoggingHandler(jdbc, CHILD, blockOnFirstEvent));
        System.out.println(READY);
        System.out.flush();
        while (true) {
          worker.processBatch();
          LockSupport.parkNanos(CHILD_POLL_PAUSE.toNanos());
        }
      }
    }
  }
}
