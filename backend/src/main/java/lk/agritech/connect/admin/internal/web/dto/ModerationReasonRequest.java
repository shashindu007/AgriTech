package lk.agritech.connect.admin.internal.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Why a listing is hidden or removed (the farmer reads it), or why a decision is taken
 * back (only administrators read it).
 */
public record ModerationReasonRequest(@NotBlank @Size(max = 500) String reason) {

}
