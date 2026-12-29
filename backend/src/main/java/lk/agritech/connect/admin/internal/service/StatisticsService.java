package lk.agritech.connect.admin.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.accounts.AccountStatisticsApi;
import lk.agritech.connect.admin.internal.web.dto.StatisticsResponse;
import lk.agritech.connect.admin.internal.web.dto.StatisticsResponse.Now;
import lk.agritech.connect.admin.internal.web.dto.StatisticsResponse.Period;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.marketplace.MarketplaceStatisticsApi;
import lk.agritech.connect.marketplace.OpenTrade;
import lk.agritech.connect.marketplace.TradePeriod;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.weather.WeatherApi;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * How the platform is used (ATC-096). Every module counts its own data, and this puts the
 * totals together. No total says who somebody is.
 */
@Service
public class StatisticsService {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private static final Set<Integer> PERIODS = Set.of(7, 30, 90);

	private final AccountStatisticsApi accounts;

	private final CropCyclesApi crops;

	private final MarketplaceStatisticsApi marketplace;

	private final WeatherApi weather;

	StatisticsService(AccountStatisticsApi accounts, CropCyclesApi crops, MarketplaceStatisticsApi marketplace,
			WeatherApi weather) {
		this.accounts = accounts;
		this.crops = crops;
		this.marketplace = marketplace;
		this.weather = weather;
	}

	/**
	 * The totals now, and of the last days with today.
	 * @param days 7, 30 or 90
	 * @throws InvalidInputException for another number of days (400, field {@code days})
	 */
	@Transactional(readOnly = true)
	public StatisticsResponse read(int days) {
		if (!PERIODS.contains(days)) {
			throw new InvalidInputException(List.of(new InvalidField("days", "Choose 7, 30 or 90 days.")));
		}
		Instant readAt = Instant.now();
		LocalDate today = LocalDate.ofInstant(readAt, SRI_LANKA);
		return new StatisticsResponse(readAt, now(), period(today.minusDays(days - 1L), today));
	}

	private Now now() {
		OpenTrade open = this.marketplace.countOpen();
		return new Now(this.accounts.countAccounts(), this.crops.countActive(), open.listings(), open.orders(),
				open.agreedValue(), this.weather.countOpenAlerts());
	}

	private Period period(LocalDate from, LocalDate to) {
		TradePeriod trade = this.marketplace.countBetween(from, to);
		return new Period(from, to, trade.created(), trade.completed(), trade.completedValue(), trade.cancelled(),
				trade.createdPerDay());
	}

}
