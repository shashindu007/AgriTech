package lk.agritech.connect.shared.error;

/**
 * One input field that failed a check, listed in the {@code errors} part of a
 * {@code VALIDATION_FAILED} error.
 *
 * @param field the field name as sent in the request, for example {@code quantity}
 * @param message a short message that says how to fix it
 */
public record InvalidField(String field, String message) {
}
