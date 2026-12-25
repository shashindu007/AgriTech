package lk.agritech.connect.shared.storage;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/** Talks to a small local server instead of Cloudflare, with made-up keys. */
class R2FileStorageTests {

	private final List<String> requests = new CopyOnWriteArrayList<>();

	private HttpServer server;

	private R2FileStorage storage;

	@BeforeEach
	void startServer() throws IOException {
		this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		this.server.createContext("/", (exchange) -> {
			String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			this.requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath() + " "
					+ exchange.getRequestHeaders().getFirst("Content-Type") + " " + body);
			exchange.sendResponseHeaders("DELETE".equals(exchange.getRequestMethod()) ? 204 : 200, -1);
			exchange.close();
		});
		this.server.start();
		this.storage = new R2FileStorage(new FileProperties.R2("test-bucket",
				"http://localhost:" + this.server.getAddress().getPort(), "test-key", "test-secret"));
	}

	@AfterEach
	void stopServer() {
		this.storage.close();
		this.server.stop(0);
	}

	@Test
	void storesAndRemovesAFileInTheBucket() {
		this.storage.store("a.jpg", "image/jpeg", "photo".getBytes(StandardCharsets.UTF_8));
		this.storage.delete("a.jpg");

		assertThat(this.requests).hasSize(2);
		assertThat(this.requests.get(0)).isEqualTo("PUT /test-bucket/a.jpg image/jpeg photo");
		assertThat(this.requests.get(1)).startsWith("DELETE /test-bucket/a.jpg");
	}

	@Test
	void aLinkIsSignedAndWorksForAShortTime() {
		String link = this.storage.link("a.jpg", Instant.now().plusSeconds(600));

		assertThat(link).contains("/test-bucket/a.jpg?", "X-Amz-Signature=").doesNotContain("test-secret");
		assertThat(link).containsPattern("X-Amz-Expires=(600|599)");
		assertThat(this.requests).isEmpty();
	}

	@Test
	void aBucketWithoutKeysStopsTheStart() {
		FileProperties.R2 halfDone = new FileProperties.R2("test-bucket", "", "", "");

		assertThatIllegalArgumentException().isThrownBy(() -> new R2FileStorage(halfDone))
			.withMessageContaining("FILES_R2_ENDPOINT");
	}

	@Test
	void theKeysAreNeverPrinted() {
		assertThat(new FileProperties.R2("test-bucket", "e", "test-key", "test-secret").toString())
			.doesNotContain("test-key", "test-secret");
	}

}
