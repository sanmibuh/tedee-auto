package org.sanmibuh.framework.observability;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.aop.framework.autoproxy.AbstractBeanFactoryAwareAdvisingPostProcessor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;

public final class IntegrationMetricsBeanPostProcessor
    extends AbstractBeanFactoryAwareAdvisingPostProcessor {

  public IntegrationMetricsBeanPostProcessor(final ObjectProvider<MeterRegistry> meterRegistry) {
    advisor =
        new DefaultPointcutAdvisor(
            new AnnotationMatchingPointcut(null, MonitoredIntegration.class, true),
            new IntegrationMetricsInterceptor(meterRegistry));
  }
}
