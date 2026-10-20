package lk.agritech.connect.shared.error;

import java.util.List;

import org.springframework.http.ProblemDetail;

/**
 * Builds the one error format used by every module (RFC 9457 "problem details"):
 *
 * <pre>
 * {
 *   "status": 400,
 *   "title": "Invalid input",
 *   "detail": "Please fix the marked fields.",
 *   "code": "VALIDATION_FAILED",
 *   "errors": [ { "field": "quantity", "message": "Enter a quantity above 0." } ]
 * }
 * </pre>
 *
 * Also for code outside Spring MVC, for example the Spring Security handlers for 401 and
 * 403, so those answers look the same.
 */
public final class ApiProblem {

	/** Name of the extra property with the {@link ErrorCode}. */
	public static final String CODE = "code";

	/** Name of the extra property with the list of {@link InvalidField}s. */
	public static final String ERRORS = "errors";

	private ApiProblem() {
	}

	public static ProblemDetail of(ErrorCode code, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
		problem.setTitle(code.title());
		problem.setProperty(CODE, code.name());
		return problem;
	}

	public static ProblemDetail invalidInput(List<InvalidField> errors) {
		ProblemDetail problem = of(ErrorCode.VALIDATION_FAILED, "Please fix the marked fields.");
		problem.setProperty(ERRORS, errors);
		return problem;
	}

}
