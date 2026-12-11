package org.sanmibuh.framework.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.sanmibuh.framework.i18n.I18nAutoConfiguration;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(
    after = {SimpleMetricsExportAutoConfiguration.class, I18nAutoConfiguration.class})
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

  @Bean
  @ConditionalOnBean(LocalizedMessages.class)
  MetricsTelegramCommand metricsTelegramCommand(
      final MeterRegistry registry, final LocalizedMessages messages) {
    return new MetricsTelegramCommand(registry, messages);
  }
}
