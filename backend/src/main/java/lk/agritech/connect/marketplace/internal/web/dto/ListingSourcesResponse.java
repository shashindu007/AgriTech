package lk.agritech.connect.marketplace.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.GrowingCrop;
import lk.agritech.connect.crops.HarvestStock;

/** What the farmer can make a listing from (ATC-054). */
@Schema(description = "My harvests with something left to list, and my active crops.")
public record ListingSourcesResponse(List<HarvestStock> harvests, List<GrowingCrop> crops) {

}
