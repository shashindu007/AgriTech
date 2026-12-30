package lk.agritech.connect;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;

/**
 * Real ports, as on the server: metrics only on the private management port, a public
 * health check without details on the normal port. See docs/monitoring/metrics.md.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "management.server.port=0")
@AutoConfigureMetrics
@Import(TestcontainersConfiguration.class)
class MonitoringEndpointsTests {

	private final HttpClient http = HttpClient.newHttpClient();

	@Value("${local.server.port}")
	private int serverPort;

	@Value("${local.management.port}")
	private int managementPort;

	@Test
	void prometheusMetricsAreOnTheManagementPort() throws Exception {
		HttpResponse<String> response = get(this.managementPort, "/actuator/prometheus");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("jvm_memory_used_bytes")
			.contains("hikaricp_connections_active")
			.contains("agritech_backup_age_seconds")
			.contains("agritech_backup_failed")
			.contains("application=\"agritech-connect\"");
	}

	@Test
	void prometheusMetricsAreNotOnThePublicPort() throws Exception {
		assertThat(get(this.serverPort, "/actuator/prometheus").statusCode()).isEqualTo(401);
	}

	@Test
	void publicHealthCheckShowsOnlyTheStatus() throws Exception {
		HttpResponse<String> response = get(this.serverPort, "/health");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
	}

	@Test
	void everyResponseOnTheRealServerHasARequestId() throws Exception {
		assertThat(get(this.serverPort, "/health").headers().firstValue("X-Request-Id"))
			.hasValueSatisfying((id) -> assertThat(id).matches("[0-9a-f-]{36}"));
		assertThat(get(this.serverPort, "/api/farms/plots").headers().firstValue("X-Request-Id")).isPresent();
	}

	@Test
	void onlyHealthAndPrometheusAreSwitchedOn() throws Exception {
		assertThat(get(this.managementPort, "/actuator/health").statusCode()).isEqualTo(200);
		assertThat(get(this.managementPort, "/actuator/env").statusCode()).isIn(401, 404);
		assertThat(get(this.managementPort, "/actuator/beans").statusCode()).isIn(401, 404);
	}

	private HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
		return this.http.send(request, HttpResponse.BodyHandlers.ofString());
	}

}
