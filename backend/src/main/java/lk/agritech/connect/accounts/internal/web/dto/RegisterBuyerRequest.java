package lk.agritech.connect.accounts.internal.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Sign-up as a buyer or trader (ATC-007). */
public record RegisterBuyerRequest(@NotNull @Valid NewAccount account, @NotNull @Valid BuyerDetails profile) {

}
