package org.sanmibuh.framework.persistence;

import java.time.Clock;
import java.util.UUID;
import org.sanmibuh.ddd.domain.DomainContext;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
public class RepositoryTestContextConfiguration {

  @Bean
  DomainContext domainContext() {
    return new DomainContext(UUID::randomUUID, Clock.systemUTC(), () -> "system");
  }
}
