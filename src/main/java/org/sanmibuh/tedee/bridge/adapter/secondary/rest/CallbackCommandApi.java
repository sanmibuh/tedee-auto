package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.model.CallbackDetailsNoId;
import com.tedee.bridge.client.model.CallbackIDsingle;
import org.sanmibuh.framework.observability.MonitoredIntegration;
import org.sanmibuh.tedee.rest.TedeeProperties;

@MonitoredIntegration(TedeeProperties.INTEGRATION)
public interface CallbackCommandApi {

  CallbackIDsingle createCallback(CallbackDetailsNoId callback);
}
