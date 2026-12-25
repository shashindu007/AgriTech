package lk.agritech.connect.accounts.internal.web.dto;

/**
 * The signed-in farmer's own profile (ATC-004). The account (email, password, roles) is
 * not part of it: that is {@code /api/accounts/me}.
 *
 * @param fullName the name of the person
 * @param profile the saved details; the phone number starts with {@code +94}
 */
public record FarmerProfileResponse(String fullName, FarmerDetails profile) {

}
