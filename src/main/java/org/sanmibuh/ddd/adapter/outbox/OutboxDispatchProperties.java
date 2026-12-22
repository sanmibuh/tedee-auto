package org.sanmibuh.ddd.adapter.outbox;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sanmibuh.outbox.dispatch")
public record OutboxDispatchProperties(
    Duration pollInterval, int batchSize, int concurrency, Duration retryDelay) {}
