package lk.agritech.connect.prices.internal.web;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.prices.internal.service.PriceImportService;
import lk.agritech.connect.prices.internal.service.PriceImportStatusService;
import lk.agritech.connect.prices.internal.web.dto.CreatePriceRequest;
import lk.agritech.connect.prices.internal.web.dto.LatestPriceImportResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceImportProblemListResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceImportResponse;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin upload of a verified price report (ATC-051), used while there is no automatic
 * import, and how the imports went (ATC-094). Only for administrators.
 */
@RestController
@RequestMapping("/api/admin/prices/imports")
@Tag(name = "prices")
class PriceImportController {

	private final PriceImportService service;

	private final PriceImportStatusService status;

	PriceImportController(PriceImportService service, PriceImportStatusService status) {
		this.service = service;
		this.status = status;
	}

	@GetMapping("/latest")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(summary = "The newest saved report of every price source",
			description = "Every source is in the list, also when it has no prices yet.")
	List<LatestPriceImportResponse> latest() {
		return this.status.latest();
	}

	@GetMapping
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(summary = "List the imports that did not save every row, newest first",
			description = "With the first 20 errors of each. A file that could not be read is not in the list.")
	PriceImportProblemListResponse problems(@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.status.problems(page, size);
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(summary = "Upload a verified price report as a CSV file",
			description = "The first line must be: " + "crop,variety,market,price_type,unit,price_min,price_max,"
					+ "price_avg. Crop and market are names from the lists, price_type is WHOLESALE, RETAIL or "
					+ "PRODUCER, unit is a code such as KG, prices are rupees. Good rows are saved; the answer lists "
					+ "every other row with its line number and reason. A file that cannot be read is a 400 and "
					+ "saves nothing.")
	PriceImportResponse upload(@Parameter(
			description = "The CSV file, saved as CSV UTF-8, at most 1 MB.") @RequestPart("file") MultipartFile file,
			@Parameter(description = "Where the report comes from, for example HARTI.") @RequestParam @NotBlank(
					message = "Choose a price source.") @Size(max = CreatePriceRequest.NAME_MAX,
							message = CreatePriceRequest.LONG_NAME) String sourceCode,
			@Parameter(
					description = "The date of the report, for example 2026-11-25. Not in the future.") @RequestParam @DateTimeFormat(
							iso = DateTimeFormat.ISO.DATE) LocalDate reportDate,
			@AuthenticationPrincipal Jwt admin) throws IOException {
		// The subject of our access tokens is the user ID (AccessTokenIssuer)
		return this.service.importFile(file.getOriginalFilename(), file.getBytes(), sourceCode, reportDate,
				Long.valueOf(admin.getSubject()));
	}

}
