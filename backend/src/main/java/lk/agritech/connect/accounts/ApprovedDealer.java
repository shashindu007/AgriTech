package lk.agritech.connect.accounts;

/**
 * The business of an agro-dealer, as an administrator approved it (ATC-008). Farmers may
 * see it. The registration number, email address and phone number of the application stay
 * in the accounts module.
 *
 * @param districtId the district of the business
 */
public record ApprovedDealer(String businessName, short districtId) {

}
