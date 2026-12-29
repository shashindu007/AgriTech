package lk.agritech.connect.prices.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.prices.internal.domain.PriceLookup;
import lk.agritech.connect.prices.internal.domain.PriceTarget;
import lk.agritech.connect.prices.internal.repository.PriceAlertQueries;
import lk.agritech.connect.prices.internal.repository.PriceAlertQueries.NewAlert;
import lk.agritech.connect.prices.internal.repository.PriceAlertQueries.PriceAlertRow;
import lk.agritech.connect.prices.internal.web.dto.ChangePriceAlertRequest;
import lk.agritech.connect.prices.internal.web.dto.CreatePriceAlertRequest;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceAlertResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer's own price alerts (ATC-052). {@link PriceAlertCheckService} compares them
 * with new prices.
 */
@Service
public class PriceAlertService {

	/** More would make the bell useless, and every new price is compared with them. */
	static final int MAX_ACTIVE = 20;

	/** All active alerts and at least the last 50 reached ones. */
	private static final int SHOWN = MAX_ACTIVE + 50;

	static final String TOO_MANY = "You already have " + MAX_ACTIVE + " active alerts. Remove one first.";

	static final String ALREADY_THERE = "You already have an active alert for these prices. Change its price instead.";

	private final PriceAlertQueries alerts;

	PriceAlertService(PriceAlertQueries alerts) {
		this.alerts = alerts;
	}

	/** My active alerts, then the ones that were reached last. */
	@Transactional(readOnly = true)
	public List<PriceAlertResponse> list(long userId) {
		return this.alerts.list(userId, SHOWN).stream().map(PriceAlertService::toResponse).toList();
	}

	/**
	 * Only prices saved from now on are compared, so a report that already reaches the
	 * target sends nothing.
	 * @throws InvalidInputException when the crop, market or unit cannot be used (400)
	 * @throws ConflictException when there are too many active alerts, or one for the
	 * same prices and direction (409)
	 */
	@Transactional
	public PriceAlertResponse create(long userId, CreatePriceAlertRequest request) {
		checkLists(request);
		checkRoom(userId);
		NewAlert alert = new NewAlert(request.cropId(), request.marketId(), request.priceType(), request.unitId(),
				new PriceTarget(request.direction(), request.targetPriceLkr()));
		try {
			return get(this.alerts.insert(userId, alert), userId);
		}
		catch (DuplicateKeyException ex) {
			throw new ConflictException(ALREADY_THERE);
		}
	}

	/**
	 * Gives the alert a new target. An alert that was reached is switched on again,
	 * because nobody changes the target of an alert they do not want.
	 * @throws NotFoundException when the alert is not this farmer's (404)
	 * @throws ConflictException as for {@link #create}
	 */
	@Transactional
	public PriceAlertResponse change(long alertId, long userId, ChangePriceAlertRequest request) {
		return switchOn(findForChange(alertId, userId), userId,
				new PriceTarget(request.direction(), request.targetPriceLkr()));
	}

	/**
	 * Switches a reached alert on again with the same target. A second call changes
	 * nothing.
	 * @throws NotFoundException when the alert is not this farmer's (404)
	 * @throws ConflictException as for {@link #create}
	 */
	@Transactional
	public PriceAlertResponse reactivate(long alertId, long userId) {
		PriceAlertRow alert = findForChange(alertId, userId);
		return alert.active() ? toResponse(alert) : switchOn(alert, userId, alert.target());
	}

	/**
	 * @throws NotFoundException when the alert is not this farmer's (404)
	 */
	@Transactional
	public void remove(long alertId, long userId) {
		if (!this.alerts.delete(alertId, userId)) {
			throw notFound();
		}
	}

	private PriceAlertResponse switchOn(PriceAlertRow alert, long userId, PriceTarget target) {
		if (!alert.active()) {
			checkRoom(userId);
		}
		try {
			this.alerts.switchOn(alert.id(), target);
		}
		catch (DuplicateKeyException ex) {
			throw new ConflictException(ALREADY_THERE);
		}
		return get(alert.id(), userId);
	}

	/** Reports every wrong choice at once. */
	private void checkLists(CreatePriceAlertRequest request) {
		List<InvalidField> errors = new ArrayList<>();
		if (!this.alerts.cropIsActive(request.cropId())) {
			errors.add(new InvalidField("cropId", "Choose a crop from the list."));
		}
		if (request.marketId() != null && !this.alerts.marketExists(request.marketId())) {
			errors.add(new InvalidField("marketId", "Choose a market from the list."));
		}
		Optional<PriceLookup.Unit> unit = this.alerts.findActiveUnit(request.unitId());
		if (unit.isEmpty()) {
			errors.add(new InvalidField("unitId", "Choose a unit from the list."));
		}
		else if (!unit.get().usableForPrices()) {
			errors.add(new InvalidField("unitId", PriceCorrectionService.AREA_UNIT));
		}
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
	}

	private void checkRoom(long userId) {
		if (this.alerts.countActive(userId) >= MAX_ACTIVE) {
			throw new ConflictException(TOO_MANY);
		}
	}

	private PriceAlertRow findForChange(long alertId, long userId) {
		return this.alerts.findForChange(alertId, userId).orElseThrow(PriceAlertService::notFound);
	}

	private PriceAlertResponse get(long alertId, long userId) {
		return this.alerts.find(alertId, userId)
			.map(PriceAlertService::toResponse)
			.orElseThrow(PriceAlertService::notFound);
	}

	private static PriceAlertResponse toResponse(PriceAlertRow row) {
		TranslatedNames crop = row.crop();
		TranslatedNames unit = row.unit();
		PriceAlertQueries.Market market = row.market();
		return new PriceAlertResponse(row.id(),
				new MarketPriceResponse.Crop(row.cropId(), crop.nameEn(), crop.nameSi(), crop.nameTa()),
				(market != null) ? new MarketPriceResponse.Market(market.id(), market.name(), market.districtId())
						: null,
				row.priceType(),
				new MarketPriceResponse.Unit(row.unitCode(), unit.nameEn(), unit.nameSi(), unit.nameTa()),
				row.target().direction(), row.target().price(), row.active(), row.reachedAt());
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Price alert");
	}

}
