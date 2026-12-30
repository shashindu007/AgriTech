package lk.agritech.connect.shared.limit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/** Where a request comes from (ATC-100). The addresses are reserved for examples. */
class ClientPlaceTests {

	@Test
	void theAddressFromCloudflareComesFirst() {
		MockHttpServletRequest request = from("203.0.113.7");
		assertThat(ClientPlace.of(request)).isEqualTo("203.0.113.7");
	}

	@ParameterizedTest
	@CsvSource(nullValues = "none", value = { "none", "''", "'  '" })
	void withoutItTheConnectionCounts(String header) {
		assertThat(ClientPlace.of(from(header))).isEqualTo("198.51.100.1");
	}

	@Test
	void aNewIpv6AddressOfTheSameHomeIsTheSamePlace() {
		String place = ClientPlace.of(from("2001:db8:1:2:aaaa::1"));

		assertThat(ClientPlace.of(from("2001:db8:1:2:bbbb:cccc::9"))).isEqualTo(place);
		assertThat(ClientPlace.of(from("2001:db8:1:3:aaaa::1"))).isNotEqualTo(place);
	}

	@Test
	void anythingElseIsKeptAsItIs() {
		assertThat(ClientPlace.of(from("not:an:address"))).isEqualTo("not:an:address");
		assertThat(ClientPlace.of(from("::ffff:203.0.113.7"))).isEqualTo("::ffff:203.0.113.7");
	}

	private static MockHttpServletRequest from(String clientIp) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr("198.51.100.1");
		if (clientIp != null) {
			request.addHeader(ClientPlace.CLIENT_IP, clientIp);
		}
		return request;
	}

}
