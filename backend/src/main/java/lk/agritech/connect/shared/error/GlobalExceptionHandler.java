package lk.agritech.connect.shared.error;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * The one place that turns every error from a controller into the format of
 * {@link ApiProblem}, for all modules.
 * <ul>
 * <li>Errors Spring creates itself (unknown URL, broken JSON, wrong method) get a
 * {@code code} added.</li>
 * <li>Failed input checks ({@code @Valid}) list each field in {@code errors}.</li>
 * <li>{@link ApiException}s keep their own code and message.</li>
 * <li>Anything else is a 500 with a general message. The details only go to the server
 * log, never to the user.</li>
 * </ul>
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	/** What PostgreSQL answers to a null character in a text, and in JSON. */
	private static final Set<String> NULL_CHARACTER_STATES = Set.of("22021", "22P05");

	@ExceptionHandler(ApiException.class)
	ProblemDetail handleApiException(ApiException ex) {
		if (ex instanceof InvalidInputException invalid) {
			return ApiProblem.invalidInput(invalid.errors());
		}
		return ApiProblem.of(ex.code(), ex.getMessage());
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		return ApiProblem.of(ErrorCode.BAD_REQUEST, "'" + ex.getName() + "' has the wrong format.");
	}

	/**
	 * PostgreSQL cannot save the null character. Nobody types one, only a program that
	 * looks for weak places, so it is a wrong request and not our mistake. Other database
	 * errors are ours.
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail handleRefusedByDatabase(DataIntegrityViolationException ex) throws Exception {
		if (ex.getRootCause() instanceof SQLException sql && NULL_CHARACTER_STATES.contains(sql.getSQLState())) {
			return ApiProblem.of(ErrorCode.BAD_REQUEST, "Remove special control characters from the text.");
		}
		return handleUnexpected(ex);
	}

	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception ex) throws Exception {
		if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
			// Let Spring Security answer: 401 if not signed in, 403 if not allowed
			throw ex;
		}
		log.error("Unexpected error", ex);
		return ApiProblem.of(ErrorCode.INTERNAL_ERROR, "Something went wrong on our side. Please try again later.");
	}

	/** {@code @Valid} on a request body failed. */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return handleExceptionInternal(ex, ApiProblem.invalidInput(fieldErrors(ex.getBindingResult())), headers, status,
				request);
	}

	/**
	 * A check on a method parameter failed, for example {@code @Positive} on a
	 * {@code @RequestParam}.
	 */
	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<InvalidField> errors = new ArrayList<>();
		ex.getParameterValidationResults()
			.forEach((result) -> result.getResolvableErrors()
				.forEach((error) -> errors
					.add(new InvalidField(result.getMethodParameter().getParameterName(), error.getDefaultMessage()))));
		return handleExceptionInternal(ex, ApiProblem.invalidInput(errors), headers, status, request);
	}

	/** Adds {@code code} to the errors Spring creates itself, so every error has one. */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
		if (response != null && response.getBody() instanceof ProblemDetail problem
				&& (problem.getProperties() == null || !problem.getProperties().containsKey(ApiProblem.CODE))) {
			ErrorCode code = ErrorCode.fromStatus(statusCode);
			problem.setTitle(code.title());
			problem.setProperty(ApiProblem.CODE, code.name());
		}
		return response;
	}

	private static List<InvalidField> fieldErrors(BindingResult result) {
		List<InvalidField> errors = new ArrayList<>();
		result.getFieldErrors()
			.forEach((error) -> errors.add(new InvalidField(error.getField(), error.getDefaultMessage())));
		result.getGlobalErrors()
			.forEach((error) -> errors.add(new InvalidField(error.getObjectName(), error.getDefaultMessage())));
		return errors;
	}

}
