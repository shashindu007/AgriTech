package lk.agritech.connect.accounts.internal.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Sign-up as an agro-dealer, which an administrator must approve (ATC-008). */
public record RegisterDealerRequest(@NotNull @Valid NewAccount account, @NotNull @Valid DealerDetails profile) {

}
