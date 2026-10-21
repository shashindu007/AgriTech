package lk.agritech.connect.shared.error;

/**
 * 409: the request is valid, but it breaks a business rule right now.
 * <p>
 * Example:
 * {@code throw new ConflictException("Only 100 kg is left. Lower the quantity.");}
 */
public class ConflictException extends ApiException {

	public ConflictException(String message) {
		super(ErrorCode.CONFLICT, message);
	}

}
