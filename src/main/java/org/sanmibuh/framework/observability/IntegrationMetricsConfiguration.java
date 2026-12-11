package org.sanmibuh.framework.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = SimpleMetricsExportAutoConfiguration.class)
public class IntegrationMetricsConfiguration {

  @Bean
  @ConditionalOnMissingBean(MeterRegistry.class)
  SimpleMeterRegistry simpleMeterRegistry() {
    return new SimpleMeterRegistry();
  }

  @Bean
  static IntegrationMetricsBeanPostProcessor integrationMetricsBeanPostProcessor(
      final ObjectProvider<MeterRegistry> meterRegistry) {
    return new IntegrationMetricsBeanPostProcessor(meterRegistry);
  }
}
