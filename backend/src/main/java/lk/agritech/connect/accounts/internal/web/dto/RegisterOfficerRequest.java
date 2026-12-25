package lk.agritech.connect.accounts.internal.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Sign-up as an agricultural officer, which an administrator must approve (ATC-008). */
public record RegisterOfficerRequest(@NotNull @Valid NewAccount account, @NotNull @Valid OfficerDetails profile) {

}
