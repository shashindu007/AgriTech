package lk.agritech.connect.shared.error;

/**
 * 404: the record does not exist, or it belongs to someone else. Both cases give the same
 * answer, so other users cannot find out which IDs exist (docs/rules/api.md).
 * <p>
 * Example: {@code throw new NotFoundException("Plot");} gives "Plot not found."
 */
public class NotFoundException extends ApiException {

	public NotFoundException(String thing) {
		super(ErrorCode.NOT_FOUND, thing + " not found.");
	}

}
