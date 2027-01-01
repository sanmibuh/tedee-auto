package org.sanmibuh.ddd.adapter.outbox;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sanmibuh.outbox.dispatch")
public record OutboxDispatchProperties(
    @DurationMin(nanos = 1) @DefaultValue("5s") Duration pollInterval,
    @Positive @DefaultValue("10") int batchSize,
    @Positive @DefaultValue("4") int concurrency,
    @DurationMin(nanos = 1) @DefaultValue("30s") Duration retryDelay,
    @DurationMin(nanos = 1) @DefaultValue("15m") Duration maxRetryDelay,
    @DurationMin(nanos = 1) @DefaultValue("30s") Duration shutdownTimeout) {}
