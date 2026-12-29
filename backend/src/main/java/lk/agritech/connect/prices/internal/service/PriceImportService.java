package lk.agritech.connect.prices.internal.service;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import lk.agritech.connect.prices.events.PricesSaved;
import lk.agritech.connect.prices.internal.domain.ImportMethod;
import lk.agritech.connect.prices.internal.domain.ImportStatus;
import lk.agritech.connect.prices.internal.domain.NewPrice;
import lk.agritech.connect.prices.internal.domain.PriceCsv;
import lk.agritech.connect.prices.internal.domain.PriceImportRules;
import lk.agritech.connect.prices.internal.domain.PriceRowError;
import lk.agritech.connect.prices.internal.repository.PriceImportQueries;
import lk.agritech.connect.prices.internal.web.dto.PriceImportResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin upload of a verified price report as a CSV file (ATC-051).
 * <p>
 * First the whole file is checked (type, size, text, header). A problem there means
 * nothing can be read, so nothing is saved and the answer is 400. Then each row is
 * checked: good rows are saved, bad rows are listed with their line number and reason.
 * Every readable upload is kept as one {@code price_imports} row, also when no row could
 * be saved, so failed imports can be listed later (ATC-094).
 */
@Service
public class PriceImportService {

	/**
	 * Enough for thousands of price rows; a bigger file is very likely the wrong file.
	 */
	static final int MAX_FILE_BYTES = 1024 * 1024;

	/** Price rows in one file (one report). */
	static final int MAX_ROWS = 5000;

	/** Problems sent back in one answer. The rest are only counted. */
	static final int MAX_ERRORS_SHOWN = 100;

	/**
	 * Problems kept in {@code price_imports.error_message} for the import status page.
	 */
	static final int MAX_ERRORS_SAVED = 20;

	/**
	 * Report dates are Sri Lanka dates, also when the server runs in another time zone.
	 */
	static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	static final String UNKNOWN_SOURCE = "Choose a price source from the list, for example HARTI.";

	static final String FUTURE_DATE = "The report date cannot be in the future.";

	static final String EMPTY_FILE = "The file is empty. Choose the CSV file with the prices.";

	static final String NOT_CSV = "Upload a .csv file. In Excel, use Save As and choose CSV UTF-8.";

	static final String TOO_BIG = "The file is larger than 1 MB. Split it into smaller files.";

	static final String NOT_UTF8 = "The file is not saved as CSV UTF-8, so Sinhala and Tamil letters could break. "
			+ "In Excel, use Save As and choose CSV UTF-8.";

	static final String WRONG_HEADER = "The first line must be the column names: "
			+ String.join(",", PriceImportRules.COLUMNS) + ".";

	static final String NO_ROWS = "The file has no price rows under the column names.";

	static final String TOO_MANY_ROWS = "The file has more than " + MAX_ROWS
			+ " price rows. Split it into smaller files.";

	private final PriceImportQueries queries;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	@Autowired
	public PriceImportService(PriceImportQueries queries, ApplicationEventPublisher events) {
		this(queries, events, Clock.system(SRI_LANKA));
	}

	PriceImportService(PriceImportQueries queries, ApplicationEventPublisher events, Clock clock) {
		this.queries = queries;
		this.events = events;
		this.clock = clock;
	}

	/**
	 * Checks and saves an uploaded price file.
	 * @param fileName the name of the file on the admin's computer
	 * @param content the file
	 * @param sourceCode where the report comes from, for example {@code HARTI}
	 * @param reportDate the date of the report; every row gets this date
	 * @param importedBy the ID of the admin, or {@code null} when it is not known
	 * @throws ApiException {@code BAD_REQUEST} when the file, source or date cannot be
	 * used
	 */
	@Transactional
	public PriceImportResponse importFile(String fileName, byte[] content, String sourceCode, LocalDate reportDate,
			Long importedBy) {
		short sourceId = this.queries.findSourceId(sourceCode.strip().toUpperCase(Locale.ROOT))
			.orElseThrow(() -> badRequest(UNKNOWN_SOURCE));
		if (reportDate.isAfter(LocalDate.now(this.clock))) {
			throw badRequest(FUTURE_DATE);
		}
		List<PriceCsv.Line> rows = readRows(fileName, content);

		PriceImportRules.Result checked = new PriceImportRules(this.queries.loadLookup(sourceId, reportDate))
			.check(rows);
		long importId = this.queries.startImport(sourceId, reportDate, ImportMethod.FILE_UPLOAD, importedBy);
		List<PriceRowError> errors = new ArrayList<>(checked.errors());
		int imported = 0;
		int rejected = checked.rejectedRows();
		for (NewPrice price : checked.good()) {
			if (this.queries.insertPrice(price, importId, sourceId, reportDate).isPresent()) {
				imported++;
			}
			else {
				// Another upload saved the same price after this file was checked
				errors.add(PriceImportRules.alreadySaved(price.line()));
				rejected++;
			}
		}
		errors.sort(Comparator.comparingInt(PriceRowError::line));

		ImportStatus status = ImportStatus.of(imported, rejected);
		this.queries.finishImport(importId, status, imported, rejected, savedText(errors));
		if (imported > 0) {
			this.events.publishEvent(new PricesSaved(importId));
		}
		List<PriceImportResponse.RowError> shown = errors.stream()
			.limit(MAX_ERRORS_SHOWN)
			.map((error) -> new PriceImportResponse.RowError(error.line(), error.column(), error.problem(),
					error.message()))
			.toList();
		return new PriceImportResponse(importId, sourceCode.strip().toUpperCase(Locale.ROOT), reportDate, status,
				imported, rejected, shown, errors.size() - shown.size());
	}

	/** The price rows of the file, after the checks of the whole file. */
	private static List<PriceCsv.Line> readRows(String fileName, byte[] content) {
		if (content == null || content.length == 0) {
			throw badRequest(EMPTY_FILE);
		}
		if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
			throw badRequest(NOT_CSV);
		}
		if (content.length > MAX_FILE_BYTES) {
			throw badRequest(TOO_BIG);
		}
		List<PriceCsv.Line> lines = PriceCsv.read(utf8(content));
		if (lines.isEmpty() || !PriceImportRules.isHeader(lines.getFirst())) {
			throw badRequest(WRONG_HEADER);
		}
		List<PriceCsv.Line> rows = lines.subList(1, lines.size());
		if (rows.isEmpty()) {
			throw badRequest(NO_ROWS);
		}
		if (rows.size() > MAX_ROWS) {
			throw badRequest(TOO_MANY_ROWS);
		}
		return rows;
	}

	/**
	 * The file as text. Bytes that are not UTF-8 stop the upload instead of being changed
	 * into wrong letters. Excel puts a byte order mark at the start of "CSV UTF-8"; it is
	 * removed.
	 */
	private static String utf8(byte[] content) {
		try {
			String text = StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT)
				.decode(ByteBuffer.wrap(content))
				.toString();
			return text.startsWith("﻿") ? text.substring(1) : text;
		}
		catch (CharacterCodingException ex) {
			throw badRequest(NOT_UTF8);
		}
	}

	/** The first problems as text for {@code price_imports.error_message}, or null. */
	private static String savedText(List<PriceRowError> errors) {
		if (errors.isEmpty()) {
			return null;
		}
		String text = errors.stream()
			.limit(MAX_ERRORS_SAVED)
			.map(PriceRowError::asText)
			.collect(Collectors.joining("\n"));
		int more = errors.size() - MAX_ERRORS_SAVED;
		return (more > 0) ? text + "\n... and " + more + " more" : text;
	}

	private static ApiException badRequest(String message) {
		return new ApiException(ErrorCode.BAD_REQUEST, message);
	}

}
