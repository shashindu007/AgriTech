package lk.agritech.connect.admin.internal.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Why a request is refused or a badge is removed. The user reads it. */
public record VerificationReasonRequest(@NotBlank @Size(max = 500) String reason) {

}
