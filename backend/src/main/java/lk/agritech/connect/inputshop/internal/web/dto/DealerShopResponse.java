package lk.agritech.connect.inputshop.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The shop of an approved dealer, as everyone who is signed in sees it (ATC-077).")
public record DealerShopResponse(long dealerId, BusinessResponse business, ShopDetails shop) {

}
