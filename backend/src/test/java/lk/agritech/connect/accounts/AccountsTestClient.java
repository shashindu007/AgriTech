package lk.agritech.connect.accounts;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.shared.security.AccessTokenIssuer;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Requests and clean-up shared by the tests of the accounts module. */
record AccountsTestClient(MockMvcTester mvc, AccessTokenIssuer issuer, JdbcTemplate jdbc) {

	void deleteAll() {
		for (String table : new String[] { "verification_requests", "files", "buyer_profiles", "dealer_profiles",
				"officer_profiles", "farmer_profiles", "sessions", "user_roles", "users" }) {
			this.jdbc.update("delete from " + table);
		}
	}

	/** A request without signing in. */
	MvcTestResult post(String path, String body) {
		return this.mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
	}

	/** A request of a signed-in user; {@code body} may be null. */
	MvcTestResult send(HttpMethod method, String path, String body, long userId, String... roles) {
		var request = this.mvc.method(method)
			.uri(path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of(roles)).value());
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON).content(body) : request).exchange();
	}

	static long idOf(MvcTestResult result) {
		String body = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
		return JsonPath.<Number>read(body, "$.id").longValue();
	}

}
