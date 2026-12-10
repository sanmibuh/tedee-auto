package org.sanmibuh.tedee;

import org.sanmibuh.tedee.notification.DisconnectionProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

@Configuration
@EnableConfigurationProperties({ServerProperties.class, DisconnectionProperties.class})
@ImportRuntimeHints(ServerRuntimeHints.class)
public class ServerConfiguration {}
