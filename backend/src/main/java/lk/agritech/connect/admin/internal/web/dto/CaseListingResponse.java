package lk.agritech.connect.admin.internal.web.dto;

/**
 * One of the listings that the reports of a case name (ATC-092, ATC-093), and what an
 * administrator can do with it.
 */
public record CaseListingResponse(ReportedListingResponse listing, boolean canHide, boolean canRemove) {

}
