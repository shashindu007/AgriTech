package lk.agritech.connect.admin.internal.web.dto;

/** How many requests wait for an administrator. */
public record VerificationCountsResponse(long dealersAndOfficers, long farmers, long buyers) {

}
