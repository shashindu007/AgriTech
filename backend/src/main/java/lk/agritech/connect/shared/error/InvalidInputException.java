package lk.agritech.connect.shared.error;

import java.util.List;

/**
 * 400 {@code VALIDATION_FAILED} for input checks that need the database, so they cannot
 * be Jakarta Validation annotations (for example "no crop has this name"). The answer
 * lists each field, the same as a failed {@code @Valid}.
 * <p>
 * Example:
 * {@code throw new InvalidInputException(List.of(new InvalidField("crop", "No crop is called 'Bens'.")));}
 */
public class InvalidInputException extends ApiException {

	private final List<InvalidField> errors;

	public InvalidInputException(List<InvalidField> errors) {
		super(ErrorCode.VALIDATION_FAILED, "Please fix the marked fields.");
		this.errors = List.copyOf(errors);
	}

	public List<InvalidField> errors() {
		return this.errors;
	}

}
