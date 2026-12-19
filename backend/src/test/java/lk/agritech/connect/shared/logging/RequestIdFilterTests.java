package lk.agritech.connect.shared.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTests {

	private final RequestIdFilter filter = new RequestIdFilter();

	@Test
	void givesANewRequestAnIdInTheHeaderAndTheLogs() throws Exception {
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicReference<String> idWhileRunning = new AtomicReference<>();

		this.filter.doFilter(new MockHttpServletRequest(), response,
				(request, res) -> idWhileRunning.set(MDC.get(RequestIdFilter.MDC_KEY)));

		String id = response.getHeader(RequestIdFilter.HEADER);
		assertThat(id).matches("[0-9a-f-]{36}");
		assertThat(idWhileRunning.get()).isEqualTo(id);
	}

	@Test
	void removesTheIdWhenTheRequestIsDone() throws Exception {
		this.filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), (request, res) -> {
		});

		assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
	}

	@Test
	void keepsAPlainIdSentByAProxy() {
		assertThat(RequestIdFilter.requestIdFrom("caddy-3f9a1c2b")).isEqualTo("caddy-3f9a1c2b");
	}

	@Test
	void replacesAnIdThatIsMissingTooShortTooLongOrOdd() {
		assertThat(RequestIdFilter.requestIdFrom(null)).matches("[0-9a-f-]{36}");
		assertThat(RequestIdFilter.requestIdFrom("abc")).matches("[0-9a-f-]{36}");
		assertThat(RequestIdFilter.requestIdFrom("a".repeat(65))).matches("[0-9a-f-]{36}");
		assertThat(RequestIdFilter.requestIdFrom("id\nINFO fake log line")).matches("[0-9a-f-]{36}");
		assertThat(RequestIdFilter.requestIdFrom("0771234567@example.lk")).matches("[0-9a-f-]{36}");
	}

}
