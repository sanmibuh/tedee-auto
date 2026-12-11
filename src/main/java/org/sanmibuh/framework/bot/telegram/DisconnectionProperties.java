package org.sanmibuh.framework.bot.telegram;

import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sanmibuh.notification.disconnection")
public record DisconnectionProperties(
    @DurationMin(nanos = 1) @DefaultValue("5m") Duration threshold) {}
