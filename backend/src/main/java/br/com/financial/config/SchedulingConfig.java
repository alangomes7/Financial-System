package br.com.financial.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(
    name = "app.notifications.scheduler-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class SchedulingConfig {}
