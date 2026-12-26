package org.sanmibuh.ddd.adapter.outbox;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(OutboxDispatchProperties.class)
public class OutboxDispatchConfiguration {}
