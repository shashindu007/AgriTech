package lk.agritech.connect.admin.internal.web.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Approves a product (ATC-084).
 *
 * @param version the version the administrator saw
 */
public record ApproveProductRequest(@NotNull(message = "Send the version of the product.") Integer version) {

}
