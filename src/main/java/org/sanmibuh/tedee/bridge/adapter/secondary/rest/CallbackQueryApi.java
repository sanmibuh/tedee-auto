package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.model.CallbackDetails;
import java.util.List;
import org.sanmibuh.framework.observability.MonitoredIntegration;
import org.sanmibuh.tedee.rest.TedeeProperties;

@MonitoredIntegration(TedeeProperties.INTEGRATION)
public interface CallbackQueryApi {

  List<CallbackDetails> getCallbacks();
}
