package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.model.BridgeDetails;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.sanmibuh.framework.observability.MonitoredIntegration;
import org.sanmibuh.tedee.rest.TedeeProperties;
import org.springframework.resilience.annotation.Retryable;

@Retryable(
    includes = TransientIntegrationException.class,
    maxRetriesString = "${sanmibuh.rest.tedee.retry.max-retries}",
    delayString = "${sanmibuh.rest.tedee.retry.initial-interval}",
    multiplierString = "${sanmibuh.rest.tedee.retry.multiplier}",
    maxDelayString = "${sanmibuh.rest.tedee.retry.max-interval}")
@MonitoredIntegration(TedeeProperties.INTEGRATION)
public interface BridgeGateway {

  BridgeDetails getDetails();
}
