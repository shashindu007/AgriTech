package lk.agritech.connect.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Switches on {@code @Scheduled}. Only for small reads that every server does for itself,
 * such as numbers for Prometheus. Work that must run once, or be tried again, is a
 * JobRunr job.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {

}
