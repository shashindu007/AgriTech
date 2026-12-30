package lk.agritech.connect.shared.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/**
 * Every kind of error the API can return. The website reads {@code code} from the error
 * body to choose the message to show (in Sinhala, English or Tamil), so a code never
 * changes once it is used.
 */
public enum ErrorCode {

	/**
	 * Request body or parameters failed the checks; see {@code errors} for each field.
	 */
	VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Invalid input"),

	/**
	 * Request could not be read, for example broken JSON or a word where a number is
	 * needed.
	 */
	BAD_REQUEST(HttpStatus.BAD_REQUEST, "Bad request"),

	/** Not signed in. */
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Sign-in needed"),

	/** Signed in, but this role may not do this. */
	FORBIDDEN(HttpStatus.FORBIDDEN, "Not allowed"),

	/**
	 * The password is right, but an administrator suspended the account (ATC-092).
	 */
	ACCOUNT_SUSPENDED(HttpStatus.FORBIDDEN, "Account suspended"),

	/** Not found, or it belongs to someone else (same answer, so IDs are not leaked). */
	NOT_FOUND(HttpStatus.NOT_FOUND, "Not found"),

	/** The HTTP method is not supported for this URL. */
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),

	/** The request breaks a business rule, for example not enough quantity left. */
	CONFLICT(HttpStatus.CONFLICT, "Conflict"),

	/** Planned produce cannot be published, because its crop is not growing any more. */
	CROP_FINISHED(HttpStatus.CONFLICT, "Crop finished"),

	/** Not possible, because the farmer has removed the plot. */
	PLOT_REMOVED(HttpStatus.CONFLICT, "Plot removed"),

	/** The buyer already has an open offer on this listing. */
	OFFER_EXISTS(HttpStatus.CONFLICT, "Offer exists"),

	/** The offer was changed after the user opened it, so nothing is saved. */
	OFFER_CHANGED(HttpStatus.CONFLICT, "Offer changed"),

	/** The offer is accepted, rejected, withdrawn or over, so it stays as it is. */
	OFFER_CLOSED(HttpStatus.CONFLICT, "Offer closed"),

	/**
	 * The order went on after the user opened it, so this step does not fit any more.
	 */
	ORDER_CHANGED(HttpStatus.CONFLICT, "Order changed"),

	/**
	 * Nobody can buy from themselves: a buyer who is also the farmer of the listing, or a
	 * farmer who is also the dealer of the product.
	 */
	OWN_LISTING(HttpStatus.CONFLICT, "Own listing"),

	/** The dealer changed the price after the farmer saw it, so nothing is ordered. */
	PRICE_CHANGED(HttpStatus.CONFLICT, "Price changed"),

	/** The user already has an open report about the same listing or its seller. */
	REPORT_EXISTS(HttpStatus.CONFLICT, "Report exists"),

	/** An uploaded file has too many bytes or pixels (ATC-101). */
	FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "File too large"),

	/** An uploaded file is not of a kind we accept, whatever its name says. */
	FILE_TYPE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "File type not allowed"),

	/** An uploaded photo is damaged. */
	FILE_UNREADABLE(HttpStatus.BAD_REQUEST, "File cannot be read"),

	/** Too many attempts in a short time (sign-in, password reset). */
	TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts"),

	/**
	 * A service outside our system (for example the weather forecast) does not answer,
	 * and there is no saved data to show instead.
	 */
	SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable"),

	/** Unexpected problem on the server. Details are only in the server log. */
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Server error");

	private final HttpStatus status;

	private final String title;

	ErrorCode(HttpStatus status, String title) {
		this.status = status;
		this.title = title;
	}

	public HttpStatus status() {
		return this.status;
	}

	public String title() {
		return this.title;
	}

	/**
	 * The code for an HTTP status, used for errors that Spring itself creates (for
	 * example 404 for an unknown URL).
	 */
	public static ErrorCode fromStatus(HttpStatusCode status) {
		for (ErrorCode code : values()) {
			if (code != VALIDATION_FAILED && code.status.value() == status.value()) {
				return code;
			}
		}
		return status.is5xxServerError() ? INTERNAL_ERROR : BAD_REQUEST;
	}

}
