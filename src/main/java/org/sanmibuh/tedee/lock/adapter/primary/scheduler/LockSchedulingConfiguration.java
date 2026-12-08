package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(TimezoneProperties.class)
public class LockSchedulingConfiguration {}
