package lk.agritech.connect.shared.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.sql.SQLException;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Every kind of error gives the same format: status, title, detail and code (and errors
 * for invalid input). A small test-only controller throws each kind.
 */
@WebMvcTest(ErrorHandlingTests.TestController.class)
@Import(ErrorHandlingTests.TestController.class) // classes inside a test class are not
													// scanned
@WithMockUser
class ErrorHandlingTests {

	@Autowired
	private MockMvcTester mvc;

	@Test
	void invalidBodyListsEachField() {
		MvcTestResult result = this.mvc.post()
			.uri("/test/plots")
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\": \"\", \"quantity\": 0}")
			.exchange();

		assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertThat(result).bodyJson().extractingPath("$.errors").asArray().hasSize(2);
		assertThat(result).bodyJson()
			.extractingPath("$.errors[?(@.field == 'quantity')].message")
			.asArray()
			.containsExactly("Enter a quantity above 0.");
	}

	@Test
	void invalidRequestParameterIsListedToo() {
		MvcTestResult result = this.mvc.get().uri("/test/page?size=-1").exchange();

		assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("size");
	}

	@Test
	void brokenJsonIsBadRequest() {
		MvcTestResult result = this.mvc.post()
			.uri("/test/plots")
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{ not json")
			.exchange();

		assertProblem(result, HttpStatus.BAD_REQUEST, "BAD_REQUEST");
	}

	@Test
	void aNullCharacterThatTheDatabaseRefusesIsBadRequest() {
		for (String state : List.of("22021", "22P05")) {
			assertProblem(this.mvc.get().uri("/test/database?state=" + state).exchange(), HttpStatus.BAD_REQUEST,
					"BAD_REQUEST");
		}
	}

	@Test
	void everyOtherDatabaseErrorIsOurs() {
		MvcTestResult result = this.mvc.get().uri("/test/database?state=23505").exchange();

		assertProblem(result, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");
		assertThat(result).bodyText().doesNotContain("secret");
	}

	@Test
	void wrongParameterTypeIsBadRequest() {
		MvcTestResult result = this.mvc.get().uri("/test/page?size=ten").exchange();

		assertProblem(result, HttpStatus.BAD_REQUEST, "BAD_REQUEST");
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("'size' has the wrong format.");
	}

	@Test
	void notFoundUsesTheMessageFromTheService() {
		MvcTestResult result = this.mvc.get().uri("/test/not-found").exchange();

		assertProblem(result, HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Plot not found.");
	}

	@Test
	void unknownUrlIsNotFound() {
		assertProblem(this.mvc.get().uri("/test/no-such-page").exchange(), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void conflictIs409() {
		MvcTestResult result = this.mvc.get().uri("/test/conflict").exchange();

		assertProblem(result, HttpStatus.CONFLICT, "CONFLICT");
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Only 100 kg is left. Lower the quantity.");
	}

	@Test
	void wrongMethodIs405() {
		assertProblem(this.mvc.delete().uri("/test/conflict").with(csrf()).exchange(), HttpStatus.METHOD_NOT_ALLOWED,
				"METHOD_NOT_ALLOWED");
	}

	@Test
	void unexpectedErrorHidesTheDetails() {
		MvcTestResult result = this.mvc.get().uri("/test/crash").exchange();

		assertProblem(result, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");
		assertThat(result).bodyText().doesNotContain("secret database detail");
	}

	@Test
	void notAllowedIsLeftToSpringSecurity() {
		assertThat(this.mvc.get().uri("/test/forbidden").exchange()).hasStatus(HttpStatus.FORBIDDEN);
	}

	private static void assertProblem(MvcTestResult result, HttpStatus status, String code) {
		assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
		assertThat(result).bodyJson().extractingPath("$.title").isEqualTo(ErrorCode.valueOf(code).title());
	}

	record CreatePlotRequest(@NotBlank(message = "Enter a plot name.") String name,
			@Positive(message = "Enter a quantity above 0.") int quantity) {
	}

	@RestController
	static class TestController {

		@PostMapping("/test/plots")
		String create(@Valid @RequestBody CreatePlotRequest request) {
			return request.name();
		}

		@GetMapping("/test/page")
		int page(@RequestParam @Positive(message = "Enter a page size above 0.") int size) {
			return size;
		}

		@GetMapping("/test/not-found")
		String notFound() {
			throw new NotFoundException("Plot");
		}

		@GetMapping("/test/conflict")
		String conflict() {
			throw new ConflictException("Only 100 kg is left. Lower the quantity.");
		}

		@GetMapping("/test/crash")
		String crash() {
			throw new IllegalStateException("secret database detail");
		}

		@GetMapping("/test/database")
		String database(@RequestParam String state) {
			throw new DataIntegrityViolationException("refused", new SQLException("secret database detail", state));
		}

		@GetMapping("/test/forbidden")
		String forbidden() {
			throw new AccessDeniedException("no");
		}

	}

}
