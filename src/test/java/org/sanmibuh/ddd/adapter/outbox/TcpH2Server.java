package org.sanmibuh.ddd.adapter.outbox;

import java.sql.Connection;
import java.util.UUID;
import javax.sql.DataSource;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.h2.tools.Server;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class TcpH2Server implements AutoCloseable {

  private final Server server;
  private final String url;

  @SneakyThrows
  static TcpH2Server start() {
    final var server = Server.createTcpServer("-tcpPort", "0", "-ifNotExists").start();
    final var url =
        "jdbc:h2:tcp://127.0.0.1:%d/mem:%s;LOCK_TIMEOUT=30000"
            .formatted(server.getPort(), UUID.randomUUID());
    return new TcpH2Server(server, url);
  }

  String url() {
    return url;
  }

  @SneakyThrows
  Connection openConnection() {
    return new DriverManagerDataSource(url, "sa", "").getConnection();
  }

  static void createOutboxSchema(final Connection connection) {
    new ResourceDatabasePopulator(new ClassPathResource("schema/outbox.sql")).populate(connection);
  }

  static AnnotationConfigApplicationContext createContext(final String url) {
    final var context = new AnnotationConfigApplicationContext();
    context.registerBean(DataSource.class, () -> new DriverManagerDataSource(url, "sa", ""));
    context.register(JdbcConfiguration.class);
    context.refresh();
    return context;
  }

  @Override
  public void close() {
    server.stop();
  }

  @Configuration(proxyBeanMethods = false)
  @EnableTransactionManagement
  static class JdbcConfiguration {

    @Bean
    JdbcTemplate jdbcTemplate(final DataSource dataSource) {
      return new JdbcTemplate(dataSource);
    }

    @Bean
    OutboxEventStore outboxEventStore(final DataSource dataSource) {
      return new JdbcOutboxEventStore(dataSource);
    }

    @Bean
    PlatformTransactionManager transactionManager(final DataSource dataSource) {
      return new JdbcTransactionManager(dataSource);
    }
  }
}
