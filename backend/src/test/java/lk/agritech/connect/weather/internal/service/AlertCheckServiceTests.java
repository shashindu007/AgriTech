package lk.agritech.connect.weather.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.PlotPlace;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.weather.internal.domain.AlertCondition;
import lk.agritech.connect.weather.internal.domain.AlertRule;
import lk.agritech.connect.weather.internal.domain.Forecast;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import lk.agritech.connect.weather.internal.repository.AlertQueries;
import lk.agritech.connect.weather.internal.repository.AlertQueries.Findings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Which places the hourly check asks for (ATC-031). Made-up places and weather. */
class AlertCheckServiceTests {

	private static final short KANDY = 4;

	private static final Instant NOW = Instant.parse("2026-12-29T04:30:00Z");

	private final List<ActiveCrop> active = new ArrayList<>();

	private final Map<Long, PlotPlace> places = new HashMap<>();

	private final CropCyclesApi crops = mock(CropCyclesApi.class);

	private final FarmsApi farms = mock(FarmsApi.class);

	private final ForecastService forecasts = mock(ForecastService.class);

	private final AlertQueries alerts = mock(AlertQueries.class);

	private final AlertCheckService service = new AlertCheckService(this.crops, this.farms, this.forecasts, this.alerts,
			Clock.fixed(NOW, ZoneOffset.UTC));

	@BeforeEach
	void rainEverywhere() {
		given(this.crops.findAllActive()).willReturn(this.active);
		given(this.farms.findPlotPlaces(anyCollection())).willReturn(this.places);
		given(this.alerts.findActiveRules())
			.willReturn(List.of(new AlertRule(1, null, null, AlertCondition.HEAVY_RAIN, new BigDecimal("50"))));
		given(this.forecasts.forPoint(any())).willReturn(rain(false));
	}

	@Test
	void fiveSmallPlotsSideBySideCostOneCall() {
		for (int id = 1; id <= 5; id++) {
			// 5 m apart
			plot(id, "7.2917" + id * 4, "80.6417");
		}

		this.service.checkAll();

		verify(this.forecasts, times(1)).forPoint(any());
		ArgumentCaptor<Findings> found = ArgumentCaptor.forClass(Findings.class);
		verify(this.alerts).save(any(), found.capture());
		assertThat(found.getValue().raised()).singleElement().satisfies((risk) -> assertThat(risk.crops()).hasSize(5));
		assertThat(this.service.squaresByDistrict()).isEqualTo(Map.of(KANDY, Set.of("7.29,80.64")));
	}

	@Test
	void plotsFarApartHaveTheirOwnForecast() {
		plot(1, "7.2917", "80.6417");
		plot(2, "7.4917", "80.6417");

		this.service.checkAll();

		verify(this.forecasts, times(2)).forPoint(any());
	}

	@Test
	void oneSquareThatFailsDoesNotStopTheOthers() {
		plot(1, "7.2917", "80.6417");
		plot(2, "7.4917", "80.6417");
		given(this.forecasts.forPoint(ForecastService.pointOf(this.places.get(1L))))
			.willThrow(new IllegalArgumentException("a bug"));

		assertThatIllegalStateException().isThrownBy(this.service::checkAll).withMessageContaining("[7.29,80.64]");

		verify(this.alerts, times(1)).save(any(), any());
	}

	@Test
	void itStopsWhenTheSourceIsDown() {
		for (int id = 1; id <= 9; id++) {
			plot(id, "7." + id, "80.6417");
		}
		given(this.forecasts.forPoint(any())).willThrow(new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "down"));

		this.service.checkAll();

		verify(this.forecasts, times(AlertCheckService.STOP_AFTER)).forPoint(any());
	}

	@Test
	void anOldForecastSavesNothing() {
		plot(1, "7.2917", "80.6417");
		given(this.forecasts.forPoint(any())).willReturn(rain(true));

		this.service.checkAll();

		verify(this.alerts, times(0)).save(any(), any());
	}

	private void plot(long id, String latitude, String longitude) {
		this.active.add(new ActiveCrop(id, id, 1, null, "GROWING"));
		this.places.put(id, new PlotPlace(id, "Bed " + id, KANDY,
				PlotLocation.of(new BigDecimal(latitude), new BigDecimal(longitude)), id, "Bed " + id));
	}

	private static ForecastService.Found rain(boolean stale) {
		ForecastDay today = new ForecastDay(LocalDate.of(2026, 12, 29), null, null, new BigDecimal("62.5"), null, null,
				null);
		return new ForecastService.Found(new Forecast(NOW, List.of(today)), stale);
	}

}
