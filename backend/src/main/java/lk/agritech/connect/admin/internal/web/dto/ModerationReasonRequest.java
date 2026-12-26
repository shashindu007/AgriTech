package lk.agritech.connect.admin.internal.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Why a decision is taken back. Only administrators read it.
 */
public record ModerationReasonRequest(@NotBlank @Size(max = 500) String reason) {

}
