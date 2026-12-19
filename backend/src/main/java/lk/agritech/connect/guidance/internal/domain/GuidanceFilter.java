package lk.agritech.connect.guidance.internal.domain;

/**
 * What the farmer is looking for (ATC-039). A filter that is not chosen is {@code null}.
 * A crop, stage or district filter matches only articles tagged with it: the system never
 * claims advice is for a crop, stage or area unless it is tagged that way (ATC-043).
 *
 * @param districtId the area the advice is for (ATC-043)
 */
public record GuidanceFilter(Integer cropId, CropStage cropStage, GuidanceTopic topic, Integer districtId) {

}
