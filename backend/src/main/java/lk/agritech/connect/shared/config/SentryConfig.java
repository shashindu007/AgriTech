package lk.agritech.connect.shared.config;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.sentry.Breadcrumb;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import io.sentry.protocol.Message;
import io.sentry.protocol.Request;
import io.sentry.protocol.SentryException;
import lk.agritech.connect.shared.privacy.PersonalData;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Removes personal data from every error before it leaves the server
 * (docs/rules/README.md, privacy), with the rules in {@link PersonalData}. Sentry itself
 * is off while {@code SENTRY_DSN} is empty; see docs/monitoring/sentry.md.
 */
@Configuration(proxyBeanMethods = false)
class SentryConfig {

	@Bean
	SentryOptions.BeforeSendCallback scrubPersonalData() {
		return (event, hint) -> scrubEvent(event);
	}

	@Bean
	SentryOptions.BeforeBreadcrumbCallback scrubBreadcrumbs() {
		return (breadcrumb, hint) -> scrubBreadcrumb(breadcrumb);
	}

	static SentryEvent scrubEvent(SentryEvent event) {
		event.setUser(null);
		Request request = event.getRequest();
		if (request != null) {
			request.setUrl(PersonalData.stripQuery(request.getUrl()));
			request.setQueryString(null);
			request.setCookies(null);
			request.setData(null);
			request.setHeaders(null);
			request.setEnvs(null);
		}
		Message message = event.getMessage();
		if (message != null) {
			message.setMessage(PersonalData.scrub(message.getMessage()));
			message.setFormatted(PersonalData.scrub(message.getFormatted()));
			// Raw values of log.error("... {}", phone): the cleaned text above is enough
			message.setParams(null);
		}
		List<SentryException> exceptions = event.getExceptions();
		if (exceptions != null) {
			exceptions.forEach((exception) -> exception.setValue(PersonalData.scrub(exception.getValue())));
		}
		return event;
	}

	static Breadcrumb scrubBreadcrumb(Breadcrumb breadcrumb) {
		breadcrumb.setMessage(PersonalData.scrub(breadcrumb.getMessage()));
		for (Map.Entry<String, Object> entry : new HashMap<>(breadcrumb.getData()).entrySet()) {
			if (entry.getValue() instanceof String value) {
				String cleaned = "url".equals(entry.getKey()) ? PersonalData.stripQuery(value)
						: PersonalData.scrub(value);
				breadcrumb.setData(entry.getKey(), cleaned);
			}
		}
		return breadcrumb;
	}

}
