package lk.agritech.connect.shared.logging;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration(proxyBeanMethods = false)
class LoggingConfig {

	/**
	 * Registered here instead of as a {@code @Component}: Spring Modulith observability
	 * wraps module beans in proxies, and a proxied filter fails to start in Tomcat. First
	 * in line, so even requests that Spring Security rejects get an id.
	 */
	@Bean
	FilterRegistrationBean<RequestIdFilter> requestIdFilter() {
		FilterRegistrationBean<RequestIdFilter> registration = new FilterRegistrationBean<>(new RequestIdFilter());
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
		return registration;
	}

}
