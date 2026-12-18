package lk.agritech.connect.guidance.internal.domain;

/**
 * What the farmer is looking for (ATC-039). A filter that is not chosen is {@code null}.
 * A crop or stage filter matches only articles tagged with it: the system never claims
 * advice is for a crop or stage unless it is tagged that way (ATC-043).
 */
public record GuidanceFilter(Integer cropId, CropStage cropStage, GuidanceTopic topic) {

}
