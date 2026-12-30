/**
 * Shared kernel used by every module. Keep it small: only cross-cutting code belongs
 * here.
 * <ul>
 * <li>{@code config} - Spring configuration shared by all modules (Jackson, scheduling,
 * OpenAPI)</li>
 * <li>{@code security} - Spring Security setup, current-user helpers, role constants
 * (ATC-002, ATC-009)</li>
 * <li>{@code error} - common error response format and global exception handler</li>
 * <li>{@code audit} - audit history service used by all modules (ATC-097)</li>
 * <li>{@code storage} - safe file upload service on Cloudflare R2 (ATC-101)</li>
 * <li>{@code masterdata} - crops, varieties, units, districts, categories, price types
 * (ATC-098)</li>
 * <li>{@code contact}, {@code geo} - phone numbers and places in Sri Lanka</li>
 * <li>{@code backup} - numbers for the backup alert, from the runs of the backup script
 * (ATC-106)</li>
 * <li>{@code mail} - low-level email sending (sign-up, password reset, ATC-087)</li>
 * </ul>
 * Shared must never depend on a business module.
 */
@ApplicationModule(displayName = "Shared Kernel", type = ApplicationModule.Type.OPEN)
package lk.agritech.connect.shared;

import org.springframework.modulith.ApplicationModule;
