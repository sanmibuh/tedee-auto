package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import static org.sanmibuh.tedee.rest.TedeeInfrastructureConfiguration.TEDEE_INTEGRATION;

import java.util.List;
import org.sanmibuh.framework.observability.MonitoredIntegration;
import org.sanmibuh.tedee.lock.domain.exception.LockTemporarilyUnavailableException;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.springframework.resilience.annotation.Retryable;

@Retryable(
    includes = LockTemporarilyUnavailableException.class,
    maxRetriesString = "${sanmibuh.rest.tedee.retry.max-retries}",
    delayString = "${sanmibuh.rest.tedee.retry.initial-interval}",
    multiplierString = "${sanmibuh.rest.tedee.retry.multiplier}",
    maxDelayString = "${sanmibuh.rest.tedee.retry.max-interval}")
@MonitoredIntegration(TEDEE_INTEGRATION)
public interface LockGateway {

  void lock(LockId lockId);

  LockView get(LockId lockId);

  List<LockView> findAll();
}
