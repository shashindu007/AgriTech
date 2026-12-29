package lk.agritech.connect.prices.internal.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.prices.events.PricesSaved;
import lk.agritech.connect.prices.internal.domain.ImportMethod;
import lk.agritech.connect.prices.internal.domain.ImportStatus;
import lk.agritech.connect.prices.internal.domain.NewPrice;
import lk.agritech.connect.prices.internal.domain.PriceLookup;
import lk.agritech.connect.prices.internal.domain.RowProblem;
import lk.agritech.connect.prices.internal.repository.PriceImportQueries;
import lk.agritech.connect.prices.internal.web.dto.PriceImportResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The admin price upload (ATC-051) without a database: the checks on the whole file, the
 * import status and the saved error text. Made-up prices only (docs/rules/README.md).
 */
class PriceImportServiceTests {

	private static final String HEADER = "crop,variety,market,price_type,unit,price_min,price_max,price_avg\n";

	private static final short HARTI = 1;

	private static final long IMPORT_ID = 42;

	/** Sri Lanka date of "now" in these tests. */
	private static final LocalDate TODAY = LocalDate.of(2026, 11, 25);

	private static final PriceLookup.Unit KG = new PriceLookup.Unit((short) 5, "KG", "WEIGHT");

	private final PriceImportQueries queries = mock();

	private final ApplicationEventPublisher events = mock();

	private PriceImportService service;

	@BeforeEach
	void setUp() {
		// 20:00 UTC on 24 Nov is already 01:30 on 25 Nov in Sri Lanka
		Clock clock = Clock.fixed(Instant.parse("2026-11-24T20:00:00Z"), PriceImportService.SRI_LANKA);
		this.service = new PriceImportService(this.queries, this.events, clock);
		when(this.queries.findSourceId("HARTI")).thenReturn(Optional.of(HARTI));
		when(this.queries.loadLookup(HARTI, TODAY)).thenReturn(
				new PriceLookup(Map.of("beans", 3), Map.of(), Map.of("dambulla dec", 2), Map.of("kg", KG), Set.of()));
		when(this.queries.startImport(eq(HARTI), any(), any(), any())).thenReturn(IMPORT_ID);
		when(this.queries.insertPrice(any(), anyLong(), anyShort(), any())).thenReturn(Optional.of(1L));
	}

	@Test
	void savesEveryGoodRowAndSucceeds() {
		PriceImportResponse response = upload(
				HEADER + "Beans,,Dambulla DEC,WHOLESALE,KG,360,400,380\n" + "Beans,,Dambulla DEC,RETAIL,KG,,,420\n");

		assertThat(response.importId()).isEqualTo(IMPORT_ID);
		assertThat(response.sourceCode()).isEqualTo("HARTI");
		assertThat(response.reportDate()).isEqualTo(TODAY);
		assertThat(response.status()).isEqualTo(ImportStatus.SUCCEEDED);
		assertThat(response.rowsImported()).isEqualTo(2);
		assertThat(response.rowsRejected()).isZero();
		assertThat(response.errors()).isEmpty();
		verify(this.queries).startImport(HARTI, TODAY, ImportMethod.FILE_UPLOAD, 7L);
		verify(this.queries).finishImport(IMPORT_ID, ImportStatus.SUCCEEDED, 2, 0, null);
		// Once for the file, not for every row (ATC-052)
		verify(this.events).publishEvent(new PricesSaved(IMPORT_ID));
	}

	@Test
	void savesGoodRowsAndListsTheBadOnesAsPartial() {
		PriceImportResponse response = upload(
				HEADER + "Beans,,Dambulla DEC,WHOLESALE,KG,,,380\n" + "Bens,,Dambulla DEC,WHOLESALE,KG,,,380\n");

		assertThat(response.status()).isEqualTo(ImportStatus.PARTIAL);
		assertThat(response.rowsImported()).isOne();
		assertThat(response.rowsRejected()).isOne();
		assertThat(response.errors()).singleElement().satisfies((error) -> {
			assertThat(error.line()).isEqualTo(3);
			assertThat(error.column()).isEqualTo("crop");
			assertThat(error.problem()).isEqualTo(RowProblem.UNKNOWN_CROP);
		});
		verify(this.queries).finishImport(eq(IMPORT_ID), eq(ImportStatus.PARTIAL), eq(1), eq(1),
				eq("Line 3: No crop is called 'Bens'. Use the English crop name from the crop list."));
	}

	@Test
	void keepsTheImportAsFailedWhenNoRowCanBeSaved() {
		PriceImportResponse response = upload(HEADER + "Bens,,Dambulla DEC,WHOLESALE,KG,,,380\n");

		assertThat(response.status()).isEqualTo(ImportStatus.FAILED);
		assertThat(response.rowsImported()).isZero();
		verify(this.queries).startImport(HARTI, TODAY, ImportMethod.FILE_UPLOAD, 7L);
		verify(this.queries, never()).insertPrice(any(), anyLong(), anyShort(), any());
		verify(this.queries).finishImport(eq(IMPORT_ID), eq(ImportStatus.FAILED), eq(0), eq(1), any());
		verifyNoInteractions(this.events);
	}

	@Test
	void aPriceSavedByAnotherUploadInTheMeantimeIsReportedNotLost() {
		when(this.queries.insertPrice(any(), anyLong(), anyShort(), any())).thenReturn(Optional.empty(),
				Optional.of(2L));

		PriceImportResponse response = upload(
				HEADER + "Beans,,Dambulla DEC,WHOLESALE,KG,,,380\n" + "Beans,,Dambulla DEC,RETAIL,KG,,,420\n");

		assertThat(response.status()).isEqualTo(ImportStatus.PARTIAL);
		assertThat(response.rowsImported()).isOne();
		assertThat(response.rowsRejected()).isOne();
		assertThat(response.errors()).singleElement().satisfies((error) -> {
			assertThat(error.line()).isEqualTo(2);
			assertThat(error.problem()).isEqualTo(RowProblem.ALREADY_SAVED);
		});
	}

	@Test
	void everyRowGetsTheSourceAndReportDateOfTheUpload() {
		upload(HEADER + "Beans,,Dambulla DEC,WHOLESALE,KG,,,380\n");

		ArgumentCaptor<NewPrice> price = ArgumentCaptor.captor();
		verify(this.queries).insertPrice(price.capture(), eq(IMPORT_ID), eq(HARTI), eq(TODAY));
		assertThat(price.getValue().cropId()).isEqualTo(3);
	}

	@Test
	void sourceCodeIsReadInAnyCase() {
		PriceImportResponse response = this.service.importFile("prices.csv",
				bytes(HEADER + "Beans,,Dambulla DEC," + "WHOLESALE,KG,,,380\n"), " harti ", TODAY, null);

		assertThat(response.sourceCode()).isEqualTo("HARTI");
		verify(this.queries).startImport(eq(HARTI), eq(TODAY), eq(ImportMethod.FILE_UPLOAD), isNull());
	}

	@Test
	void showsAtMost100ErrorsAndSavesAtMost20() {
		StringBuilder file = new StringBuilder(HEADER);
		for (int i = 0; i < 120; i++) {
			file.append("Bens,,Dambulla DEC,WHOLESALE,KG,,,380\n");
		}

		PriceImportResponse response = upload(file.toString());

		assertThat(response.errors()).hasSize(PriceImportService.MAX_ERRORS_SHOWN);
		assertThat(response.errorsNotShown()).isEqualTo(20);
		assertThat(response.rowsRejected()).isEqualTo(120);
		ArgumentCaptor<String> saved = ArgumentCaptor.captor();
		verify(this.queries).finishImport(eq(IMPORT_ID), eq(ImportStatus.FAILED), eq(0), eq(120), saved.capture());
		assertThat(saved.getValue().lines()).hasSize(PriceImportService.MAX_ERRORS_SAVED + 1);
		assertThat(saved.getValue()).endsWith("... and 100 more");
	}

	@Test
	void removesTheMarkExcelPutsAtTheStartOfCsvUtf8() {
		PriceImportResponse response = upload("﻿" + HEADER + "Beans,,Dambulla DEC,WHOLESALE,KG,,,380\n");

		assertThat(response.status()).isEqualTo(ImportStatus.SUCCEEDED);
	}

	@Test
	void unknownSourceIsRejected() {
		assertBadRequest(() -> this.service.importFile("prices.csv", bytes(HEADER), "NOPE", TODAY, 7L),
				PriceImportService.UNKNOWN_SOURCE);
	}

	@Test
	void reportDateInTheFutureIsRejected() {
		assertBadRequest(() -> this.service.importFile("prices.csv", bytes(HEADER), "HARTI", TODAY.plusDays(1), 7L),
				PriceImportService.FUTURE_DATE);
	}

	@Test
	void emptyFileIsRejected() {
		assertBadRequest(() -> this.service.importFile("prices.csv", new byte[0], "HARTI", TODAY, 7L),
				PriceImportService.EMPTY_FILE);
		assertBadRequest(() -> this.service.importFile("prices.csv", null, "HARTI", TODAY, 7L),
				PriceImportService.EMPTY_FILE);
	}

	@Test
	void fileThatIsNotCsvIsRejected() {
		assertBadRequest(() -> this.service.importFile("prices.xlsx", bytes(HEADER), "HARTI", TODAY, 7L),
				PriceImportService.NOT_CSV);
		assertBadRequest(() -> this.service.importFile(null, bytes(HEADER), "HARTI", TODAY, 7L),
				PriceImportService.NOT_CSV);
	}

	@Test
	void headerWithEmptyValuesAtTheEndIsAccepted() {
		// Excel and Google Sheets save ",," when a cell to the right was ever used
		PriceImportResponse response = upload("crop,variety,market,price_type,unit,price_min,price_max,price_avg,,\n"
				+ "Beans,,Dambulla DEC,WHOLESALE,KG,360,400,380,,\n");

		assertThat(response.status()).isEqualTo(ImportStatus.SUCCEEDED);
		assertThat(response.rowsImported()).isEqualTo(1);
	}

	@Test
	void csvNameInCapitalsIsAccepted() {
		PriceImportResponse response = this.service.importFile("PRICES.CSV",
				bytes(HEADER + "Beans,,Dambulla DEC,WHOLESALE,KG,,,380\n"), "HARTI", TODAY, 7L);

		assertThat(response.status()).isEqualTo(ImportStatus.SUCCEEDED);
	}

	@Test
	void fileLargerThan1MbIsRejected() {
		byte[] big = new byte[PriceImportService.MAX_FILE_BYTES + 1];

		assertBadRequest(() -> this.service.importFile("prices.csv", big, "HARTI", TODAY, 7L),
				PriceImportService.TOO_BIG);
	}

	@Test
	void fileThatIsNotUtf8IsRejected() {
		// "é" saved as Windows-1252: one byte that is not UTF-8
		byte[] content = { 'c', 'r', 'o', 'p', (byte) 0xE9, '\n' };

		assertBadRequest(() -> this.service.importFile("prices.csv", content, "HARTI", TODAY, 7L),
				PriceImportService.NOT_UTF8);
	}

	@Test
	void wrongHeaderIsRejected() {
		assertBadRequest(() -> upload("crop,market,price\nBeans,Dambulla DEC,380\n"), PriceImportService.WRONG_HEADER);
		assertBadRequest(() -> upload("\n\n"), PriceImportService.WRONG_HEADER);
	}

	@Test
	void fileWithOnlyTheHeaderIsRejected() {
		assertBadRequest(() -> upload(HEADER + "\n\n"), PriceImportService.NO_ROWS);
	}

	@Test
	void fileWithTooManyRowsIsRejected() {
		String file = HEADER + "Beans,,Dambulla DEC,WHOLESALE,KG,,,380\n".repeat(PriceImportService.MAX_ROWS + 1);

		assertBadRequest(() -> upload(file), PriceImportService.TOO_MANY_ROWS);
	}

	@Test
	void nothingIsSavedWhenTheFileCannotBeRead() {
		assertBadRequest(() -> upload("crop,price\n"), PriceImportService.WRONG_HEADER);

		verify(this.queries, never()).startImport(anyShort(), any(), any(), any());
		verify(this.queries, never()).finishImport(anyLong(), any(), anyInt(), anyInt(), any());
	}

	private PriceImportResponse upload(String text) {
		return this.service.importFile("prices.csv", bytes(text), "HARTI", TODAY, 7L);
	}

	private static byte[] bytes(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static void assertBadRequest(Runnable upload, String message) {
		assertThatExceptionOfType(ApiException.class).isThrownBy(upload::run).satisfies((ex) -> {
			assertThat(ex.code()).isEqualTo(ErrorCode.BAD_REQUEST);
			assertThat(ex.getMessage()).isEqualTo(message);
		});
	}

}
