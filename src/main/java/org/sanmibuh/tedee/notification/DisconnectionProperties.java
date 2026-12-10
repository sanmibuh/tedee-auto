package org.sanmibuh.tedee.notification;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sanmibuh.notification.disconnection")
public record DisconnectionProperties(@Nullable Duration threshold) {}
