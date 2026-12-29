package lk.agritech.connect.prices.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import lk.agritech.connect.prices.events.PricesSaved;
import lk.agritech.connect.prices.internal.domain.ImportMethod;
import lk.agritech.connect.prices.internal.domain.ImportStatus;
import lk.agritech.connect.prices.internal.domain.NewPrice;
import lk.agritech.connect.prices.internal.domain.PriceCsv;
import lk.agritech.connect.prices.internal.domain.PriceImportRules;
import lk.agritech.connect.prices.internal.domain.PriceRowError;
import lk.agritech.connect.prices.internal.domain.RowProblem;
import lk.agritech.connect.prices.internal.repository.MarketPriceQueries;
import lk.agritech.connect.prices.internal.repository.PriceImportQueries;
import lk.agritech.connect.prices.internal.web.dto.CreatePriceRequest;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceFormOptionsResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An admin types one reference price into the form (ATC-051).
 * <p>
 * The form is checked as one row of a price file, with the same {@link PriceImportRules},
 * so a typed price and an uploaded price follow the same rules. The price is kept as an
 * import with method {@code MANUAL}, so it shows up with the uploads (ATC-094).
 */
@Service
public class PriceEntryService {

	/**
	 * The JSON field of the form for each column of a price file. The problems that are
	 * about the whole row (no price at all) are put on {@code prices}.
	 */
	static final Map<String, String> FIELDS = Map.of("crop", "crop", "variety", "variety", "market", "market",
			"price_type", "priceType", "unit", "unit", "price_min", "priceMin", "price_max", "priceMax", "price_avg",
			"priceAvg");

	static final String WHOLE_ROW_FIELD = "prices";

	private final PriceImportQueries importQueries;

	private final MarketPriceQueries priceQueries;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	@Autowired
	public PriceEntryService(PriceImportQueries importQueries, MarketPriceQueries priceQueries,
			ApplicationEventPublisher events) {
		this(importQueries, priceQueries, events, Clock.system(PriceImportService.SRI_LANKA));
	}

	PriceEntryService(PriceImportQueries importQueries, MarketPriceQueries priceQueries,
			ApplicationEventPublisher events, Clock clock) {
		this.importQueries = importQueries;
		this.priceQueries = priceQueries;
		this.events = events;
		this.clock = clock;
	}

	/**
	 * Checks and saves one typed price.
	 * @param addedBy the ID of the admin
	 * @return the saved price, as the price list shows it
	 * @throws InvalidInputException when a field breaks a rule (400)
	 * @throws ConflictException when this price is already saved for the source and
	 * report date (409)
	 */
	@Transactional
	public MarketPriceResponse addPrice(CreatePriceRequest request, Long addedBy) {
		String sourceCode = request.sourceCode().strip().toUpperCase(Locale.ROOT);
		short sourceId = this.importQueries.findSourceId(sourceCode)
			.orElseThrow(() -> invalid("sourceCode", PriceImportService.UNKNOWN_SOURCE));
		LocalDate reportDate = request.reportDate();
		if (reportDate.isAfter(LocalDate.now(this.clock))) {
			throw invalid("reportDate", PriceImportService.FUTURE_DATE);
		}

		PriceImportRules.Result checked = new PriceImportRules(this.importQueries.loadLookup(sourceId, reportDate))
			.check(List.of(asRow(request)));
		if (checked.good().isEmpty()) {
			throw problem(checked.errors());
		}

		NewPrice price = checked.good().getFirst();
		long importId = this.importQueries.startImport(sourceId, reportDate, ImportMethod.MANUAL, addedBy);
		// Another admin saved the same price after the check: the rollback also removes
		// the import
		long priceId = this.importQueries.insertPrice(price, importId, sourceId, reportDate)
			.orElseThrow(PriceEntryService::alreadySaved);
		this.importQueries.finishImport(importId, ImportStatus.SUCCEEDED, 1, 0, null);
		this.events.publishEvent(new PricesSaved(importId));
		return this.priceQueries.findById(priceId)
			.map(ReferencePriceService::toResponse)
			.orElseThrow(() -> new IllegalStateException("Price " + priceId + " was saved but cannot be read"));
	}

	/**
	 * Every source, market, active crop and price unit, for the drop-downs of the form.
	 */
	@Transactional(readOnly = true)
	public PriceFormOptionsResponse formOptions() {
		PriceImportQueries.FormLists lists = this.importQueries.loadFormLists();
		return new PriceFormOptionsResponse(
				lists.sources()
					.stream()
					.map((source) -> new PriceFormOptionsResponse.Source(source.code(), source.name()))
					.toList(),
				lists.crops()
					.stream()
					.map((crop) -> new PriceFormOptionsResponse.Crop(crop.id(), crop.nameEn(), crop.nameSi(),
							crop.nameTa(), crop.varieties()))
					.toList(),
				lists.markets()
					.stream()
					.map((market) -> new MarketPriceResponse.Market(market.id(), market.name(), market.districtId()))
					.toList(),
				lists.units()
					.stream()
					.map((unit) -> new PriceFormOptionsResponse.Unit(unit.code(), unit.nameEn(), unit.nameSi(),
							unit.nameTa()))
					.toList());
	}

	/**
	 * The form as one row of a price file, in the order of
	 * {@link PriceImportRules#COLUMNS}.
	 */
	private static PriceCsv.Line asRow(CreatePriceRequest request) {
		return new PriceCsv.Line(1,
				List.of(request.crop(), text(request.variety()), request.market(), request.priceType().name(),
						request.unit(), text(request.priceMin()), text(request.priceMax()), text(request.priceAvg())),
				false);
	}

	private static String text(String value) {
		return (value != null) ? value.strip() : "";
	}

	/** {@code toPlainString}, so 1000 is never written as {@code 1E+3}. */
	private static String text(BigDecimal value) {
		return (value != null) ? value.toPlainString() : "";
	}

	/** A price that is already saved is a conflict; every other problem is a field. */
	private static ApiException problem(List<PriceRowError> errors) {
		if (errors.stream().anyMatch((error) -> error.problem() == RowProblem.ALREADY_SAVED)) {
			return alreadySaved();
		}
		return new InvalidInputException(errors.stream()
			.map((error) -> new InvalidField((error.column() != null) ? FIELDS.get(error.column()) : WHOLE_ROW_FIELD,
					error.message()))
			.toList());
	}

	private static ConflictException alreadySaved() {
		return new ConflictException(
				"This price is already saved for this source and report date. " + "Correct the saved price instead.");
	}

	private static InvalidInputException invalid(String field, String message) {
		return new InvalidInputException(List.of(new InvalidField(field, message)));
	}

}
