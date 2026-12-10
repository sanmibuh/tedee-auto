package org.sanmibuh.framework.notifier.telegram;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sanmibuh.notification.summary")
public record SummaryProperties(String cron) {}
