package lk.agritech.connect.inputshop.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.shared.contact.PhoneNumber;

/**
 * What a dealer tells farmers about the shop (ATC-077). All of it is public.
 *
 * @param description a few words about the shop, or null
 * @param address the street and town
 * @param phone a Sri Lankan phone number for customers
 * @param openingHours in the words of the dealer, or null
 * @param location the place on the map, or null
 */
public record ShopDetails(
		@Schema(nullable = true) @Size(max = 1000,
				message = "Use at most 1000 characters for the description.") @Pattern(regexp = "[^\\x00]*",
						message = BAD_CHARS) String description,
		@NotNull(message = ADDRESS) @Size(max = 200, message = "Use at most 200 characters for the address.") @Pattern(
				regexp = NO_CONTROL_CHARS, message = BAD_CHARS) String address,
		@NotNull(message = PHONE) @Pattern(regexp = PhoneNumber.FORMAT, message = PHONE) String phone,
		@Schema(nullable = true) @Size(max = 200,
				message = "Use at most 200 characters for the opening hours.") @Pattern(regexp = NO_CONTROL_CHARS,
						message = BAD_CHARS) String openingHours,
		@Schema(nullable = true) @Valid ShopPoint location) {

	static final String ADDRESS = "Enter the address of the shop.";

	static final String PHONE = "Enter a phone number like 077 123 4567.";

	static final String BAD_CHARS = "This has characters that are not allowed.";

	private static final String NO_CONTROL_CHARS = "^[^\\p{Cntrl}\\x00]+$";

	public ShopDetails {
		description = emptyToNull(description);
		address = emptyToNull(address);
		phone = emptyToNull(phone);
		openingHours = emptyToNull(openingHours);
	}

	/** A field that was left empty. */
	private static String emptyToNull(String text) {
		return (text == null || text.isBlank()) ? null : text.strip();
	}

}
