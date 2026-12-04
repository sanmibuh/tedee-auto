package org.sanmibuh.framework.rest;

import org.sanmibuh.framework.i18n.I18nAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

@AutoConfiguration(after = I18nAutoConfiguration.class)
@Import(GlobalExceptionHandler.class)
public class RestAutoConfiguration {}
