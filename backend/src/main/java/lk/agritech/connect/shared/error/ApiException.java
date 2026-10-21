package lk.agritech.connect.shared.error;

/**
 * An error that the API shows to the user with a clear message. Throw one of the
 * subclasses from a service; {@code GlobalExceptionHandler} turns it into the error
 * format of {@link ApiProblem}.
 * <p>
 * The message is shown to the user, so write it in simple words, say how to fix the
 * problem, and never put private data in it.
 */
public class ApiException extends RuntimeException {

	private final ErrorCode code;

	public ApiException(ErrorCode code, String message) {
		super(message);
		this.code = code;
	}

	public ErrorCode code() {
		return this.code;
	}

}
