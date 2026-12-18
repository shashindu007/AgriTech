package lk.agritech.connect.guidance.internal.domain;

/**
 * What a guidance article is about (ATC-039). Same values as the
 * {@code guidance_articles.topic} check in the database. Listed in the order of the work
 * on a farm, so lists show land preparation first and harvest last.
 */
public enum GuidanceTopic {

	LAND_PREP, PLANTING, IRRIGATION, FERTILIZER, PEST_DISEASE, SAFE_HANDLING, HARVEST

}
