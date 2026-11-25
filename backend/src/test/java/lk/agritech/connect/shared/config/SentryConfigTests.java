package lk.agritech.connect.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import io.sentry.Breadcrumb;
import io.sentry.Hint;
import io.sentry.SentryEvent;
import io.sentry.protocol.Message;
import io.sentry.protocol.Request;
import io.sentry.protocol.SentryException;
import io.sentry.protocol.User;
import org.junit.jupiter.api.Test;

class SentryConfigTests {

	private final SentryConfig config = new SentryConfig();

	@Test
	void hidesSriLankanPhoneNumbers() {
		assertThat(SentryConfig.scrubText("call 0771234567")).isEqualTo("call [phone]");
		assertThat(SentryConfig.scrubText("call 94771234567")).isEqualTo("call [phone]");
		assertThat(SentryConfig.scrubText("call +94 77 123 4567")).isEqualTo("call [phone]");
		assertThat(SentryConfig.scrubText("call 077-123-4567")).isEqualTo("call [phone]");
	}

	@Test
	void keepsABareNineDigitNumberBecauseItCouldBeAnId() {
		assertThat(SentryConfig.scrubText("order 771234567")).isEqualTo("order 771234567");
	}

	@Test
	void hidesEmailAddresses() {
		assertThat(SentryConfig.scrubText("sent to nimal.perera+farm@example.lk")).isEqualTo("sent to [email]");
	}

	@Test
	void hidesExactMapPointsButKeepsNormalDecimals() {
		assertThat(SentryConfig.scrubText("plot at 6.927079, 79.861243")).isEqualTo("plot at [location], [location]");
		assertThat(SentryConfig.scrubText("price 125.50, area 0.405")).isEqualTo("price 125.50, area 0.405");
	}

	@Test
	void leavesNullAlone() {
		assertThat(SentryConfig.scrubText(null)).isNull();
		assertThat(SentryConfig.stripQuery(null)).isNull();
	}

	@Test
	void dropsTheQueryStringOfAUrl() {
		assertThat(SentryConfig.stripQuery("https://api.example/api/farms/plots?phone=0771234567"))
			.isEqualTo("https://api.example/api/farms/plots");
		assertThat(SentryConfig.stripQuery("/api/farms/plots/12")).isEqualTo("/api/farms/plots/12");
	}

	@Test
	void removesTheUserAndPrivatePartsOfTheRequest() {
		SentryEvent event = new SentryEvent();
		User user = new User();
		user.setEmail("nimal@example.lk");
		event.setUser(user);
		Request request = new Request();
		request.setUrl("https://api.example/api/farms/plots?lat=6.927079");
		request.setQueryString("lat=6.927079");
		request.setCookies("refresh=secret");
		request.setData("{\"phone\":\"0771234567\"}");
		request.setHeaders(Map.of("Authorization", "Bearer secret"));
		request.setEnvs(Map.of("REMOTE_ADDR", "203.0.113.5"));
		event.setRequest(request);

		SentryEvent sent = this.config.scrubPersonalData().execute(event, new Hint());

		assertThat(sent.getUser()).isNull();
		assertThat(sent.getRequest().getUrl()).isEqualTo("https://api.example/api/farms/plots");
		assertThat(sent.getRequest().getQueryString()).isNull();
		assertThat(sent.getRequest().getCookies()).isNull();
		assertThat(sent.getRequest().getData()).isNull();
		assertThat(sent.getRequest().getHeaders()).isNull();
		assertThat(sent.getRequest().getEnvs()).isNull();
	}

	@Test
	void cleansTheLogMessageAndDropsItsRawValues() {
		SentryEvent event = new SentryEvent();
		Message message = new Message();
		message.setMessage("SMS to {} failed");
		message.setFormatted("SMS to 0771234567 failed");
		message.setParams(List.of("0771234567"));
		event.setMessage(message);

		SentryEvent sent = this.config.scrubPersonalData().execute(event, new Hint());

		assertThat(sent.getMessage().getFormatted()).isEqualTo("SMS to [phone] failed");
		assertThat(sent.getMessage().getMessage()).isEqualTo("SMS to {} failed");
		assertThat(sent.getMessage().getParams()).isNull();
	}

	@Test
	void cleansExceptionMessages() {
		SentryEvent event = new SentryEvent();
		SentryException exception = new SentryException();
		exception.setValue("No farmer with email nimal@example.lk");
		event.setExceptions(List.of(exception));

		SentryEvent sent = this.config.scrubPersonalData().execute(event, new Hint());

		assertThat(sent.getExceptions()).singleElement()
			.satisfies((value) -> assertThat(value.getValue()).isEqualTo("No farmer with email [email]"));
	}

	@Test
	void cleansBreadcrumbs() {
		Breadcrumb breadcrumb = new Breadcrumb();
		breadcrumb.setMessage("Looking up 0771234567");
		breadcrumb.setData("url", "/api/farms/plots?lat=6.927079");
		breadcrumb.setData("note", "near 6.927079");
		breadcrumb.setData("status", 500);

		Breadcrumb sent = this.config.scrubBreadcrumbs().execute(breadcrumb, new Hint());

		assertThat(sent.getMessage()).isEqualTo("Looking up [phone]");
		assertThat(sent.getData()).containsEntry("url", "/api/farms/plots")
			.containsEntry("note", "near [location]")
			.containsEntry("status", 500);
	}

}
