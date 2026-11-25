package lk.agritech.connect.shared.config;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import io.sentry.Breadcrumb;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import io.sentry.protocol.Message;
import io.sentry.protocol.Request;
import io.sentry.protocol.SentryException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Removes personal data from every error before it leaves the server
 * (docs/rules/README.md, privacy). Same rules as {@code frontend/src/app/sentry.ts}.
 * Sentry itself is off while {@code SENTRY_DSN} is empty; see docs/monitoring/sentry.md.
 */
@Configuration(proxyBeanMethods = false)
class SentryConfig {

	private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+");

	// +94, 94 or 0, then 9 digits. A bare 9 digits is not matched: it would also hide
	// IDs.
	private static final Pattern PHONE = Pattern.compile("(?:\\+94|\\b94|\\b0)(?:[\\s-]?\\d){9}\\b");

	// 4 or more decimals, such as 6.927079, is an exact location
	private static final Pattern COORDINATE = Pattern.compile("-?\\d{1,3}\\.\\d{4,}");

	@Bean
	SentryOptions.BeforeSendCallback scrubPersonalData() {
		return (event, hint) -> scrubEvent(event);
	}

	@Bean
	SentryOptions.BeforeBreadcrumbCallback scrubBreadcrumbs() {
		return (breadcrumb, hint) -> scrubBreadcrumb(breadcrumb);
	}

	static String scrubText(String text) {
		if (text == null) {
			return null;
		}
		String result = EMAIL.matcher(text).replaceAll("[email]");
		result = PHONE.matcher(result).replaceAll("[phone]");
		return COORDINATE.matcher(result).replaceAll("[location]");
	}

	static String stripQuery(String url) {
		if (url == null) {
			return null;
		}
		int question = url.indexOf('?');
		return (question < 0) ? url : url.substring(0, question);
	}

	static SentryEvent scrubEvent(SentryEvent event) {
		event.setUser(null);
		Request request = event.getRequest();
		if (request != null) {
			request.setUrl(stripQuery(request.getUrl()));
			request.setQueryString(null);
			request.setCookies(null);
			request.setData(null);
			request.setHeaders(null);
			request.setEnvs(null);
		}
		Message message = event.getMessage();
		if (message != null) {
			message.setMessage(scrubText(message.getMessage()));
			message.setFormatted(scrubText(message.getFormatted()));
			// Raw values of log.error("... {}", phone): the cleaned text above is enough
			message.setParams(null);
		}
		List<SentryException> exceptions = event.getExceptions();
		if (exceptions != null) {
			exceptions.forEach((exception) -> exception.setValue(scrubText(exception.getValue())));
		}
		return event;
	}

	static Breadcrumb scrubBreadcrumb(Breadcrumb breadcrumb) {
		breadcrumb.setMessage(scrubText(breadcrumb.getMessage()));
		for (Map.Entry<String, Object> entry : new HashMap<>(breadcrumb.getData()).entrySet()) {
			if (entry.getValue() instanceof String value) {
				String cleaned = "url".equals(entry.getKey()) ? stripQuery(value) : scrubText(value);
				breadcrumb.setData(entry.getKey(), cleaned);
			}
		}
		return breadcrumb;
	}

}
