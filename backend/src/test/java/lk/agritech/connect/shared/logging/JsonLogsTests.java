package lk.agritech.connect.shared.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.junit.jupiter.api.Test;

import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.logback.StructuredLogEncoder;
import org.springframework.core.env.Environment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.ResourcePropertySource;

/**
 * JSON logs as in Docker ({@code LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs}): Spring Boot's
 * real encoder with our real {@code application.properties}. One JSON object per line,
 * with the request id, and without personal data.
 */
class JsonLogsTests {

	@Test
	void writesOneJsonLineWithTheRequestIdAndNoPersonalData() throws IOException {
		LoggerContext context = new LoggerContext();
		context.putObject(Environment.class.getName(), applicationEnvironment());
		StructuredLogEncoder encoder = new StructuredLogEncoder();
		encoder.setContext(context);
		encoder.setFormat("ecs");
		encoder.start();
		LoggingEvent event = new LoggingEvent(JsonLogsTests.class.getName(), context.getLogger("test"), Level.ERROR,
				"SMS to {} at {} failed", new IllegalStateException("No farmer with email nimal@example.lk"),
				new Object[] { "0771234567", "6.927079" });
		event.setMDCPropertyMap(Map.of(RequestIdFilter.MDC_KEY, "test-request-1234"));

		String line = new String(encoder.encode(event), StandardCharsets.UTF_8).strip();

		assertThat(line).startsWith("{")
			.endsWith("}")
			.doesNotContain("\n")
			.contains("\"message\":\"SMS to [phone] at [location] failed\"")
			.contains("\"requestId\":\"test-request-1234\"")
			.contains("\"name\":\"agritech-connect\"")
			.contains("No farmer with email [email]")
			.doesNotContain("0771234567", "nimal@example.lk", "6.927079");
	}

	@Test
	@SuppressWarnings({ "unchecked", "rawtypes" })
	void cleansEveryTextValueOfALogLine() {
		JsonWriter<Map<String, String>> writer = JsonWriter.of((members) -> {
			members.add("message", (event) -> event.get("message"));
			members.add("error", (event) -> event.get("error"));
			new PersonalDataLogCustomizer().customize((JsonWriter.Members) members);
		});

		String json = writer.writeToString(
				Map.of("message", "call 0771234567", "error", "IllegalStateException: no farmer nimal@example.lk"));

		assertThat(json).contains("call [phone]").contains("no farmer [email]");
	}

	private static Environment applicationEnvironment() throws IOException {
		StandardEnvironment environment = new StandardEnvironment();
		environment.getPropertySources()
			.addFirst(new ResourcePropertySource(new ClassPathResource("application.properties")));
		return environment;
	}

}
