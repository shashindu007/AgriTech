package lk.agritech.connect.weather.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.PlotPlace;
import lk.agritech.connect.farms.PlotSummary;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.weather.internal.client.OpenMeteoClient;
import lk.agritech.connect.weather.internal.client.WeatherSourceException;
import lk.agritech.connect.weather.internal.domain.DistrictTown;
import lk.agritech.connect.weather.internal.domain.Forecast;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import lk.agritech.connect.weather.internal.domain.PlaceKind;
import lk.agritech.connect.weather.internal.domain.WeatherPoint;
import lk.agritech.connect.weather.internal.repository.ForecastQueries;
import lk.agritech.connect.weather.internal.web.dto.ForecastPlace;
import lk.agritech.connect.weather.internal.web.dto.ForecastResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Where a forecast comes from, and what happens when Open-Meteo fails (ATC-032).
 */
class ForecastServiceTests {

	private static final int KANDY = 4;

	private static final WeatherPoint POINT = DistrictTown.KANDY.point();

	private static final String KEY = "7.29,80.63";

	private static final long FARMER = 5;

	private static final long PLOT = 7;

	/** A public viewpoint, not a real farm. */
	private static final PlotLocation HILL = PlotLocation.of(new BigDecimal("6.999912"), new BigDecimal("80.760049"));

	private static final WeatherPoint ROUNDED_HILL = new WeatherPoint(new BigDecimal("7.000"),
			new BigDecimal("80.760"));

	/** 20 Dec, 10:00 in Sri Lanka. */
	private static final Instant NOW = Instant.parse("2026-12-20T04:30:00Z");

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

	private final ForecastCache cache = mock(ForecastCache.class);

	private final ForecastQueries queries = mock(ForecastQueries.class);

	private final OpenMeteoClient source = mock(OpenMeteoClient.class);

	private final FarmsApi farms = mock(FarmsApi.class);

	private ForecastService service;

	@BeforeEach
	void nothingIsSaved() {
		given(this.cache.find(KEY)).willReturn(Optional.empty());
		given(this.cache.startRefresh(KEY)).willReturn(true);
		given(this.queries.findNewest(KEY)).willReturn(Optional.empty());
		given(this.source.fetchDays(POINT)).willReturn(List.of(day(TODAY), day(TODAY.plusDays(1))));
		this.service = at(NOW);
	}

	@Test
	void unknownDistrictIsNotFound() {
		assertThatExceptionOfType(NotFoundException.class).isThrownBy(() -> this.service.forDistrict(26));
	}

	@Test
	void aFreshCopyNeedsNoDatabaseAndNoOutsideCall() {
		given(this.cache.find(KEY)).willReturn(Optional.of(fetched(Duration.ofHours(1), TODAY)));

		ForecastResponse response = this.service.forDistrict(KANDY);

		assertThat(response.stale()).isFalse();
		assertThat(response.source()).isEqualTo("OPEN_METEO");
		verifyNoInteractions(this.queries, this.source);
	}

	@Test
	void aFreshSavedForecastIsUsedAndCopiedForTheTimeItHasLeft() {
		Forecast saved = fetched(Duration.ofHours(1), TODAY);
		given(this.queries.findNewest(KEY)).willReturn(Optional.of(saved));

		assertThat(this.service.forDistrict(KANDY).stale()).isFalse();

		verify(this.cache).put(KEY, saved, Duration.ofHours(2));
		verifyNoInteractions(this.source);
	}

	@Test
	void afterThreeHoursANewForecastIsFetchedAndSaved() {
		given(this.queries.findNewest(KEY)).willReturn(Optional.of(fetched(Duration.ofHours(3), TODAY)));

		ForecastResponse response = this.service.forDistrict(KANDY);

		assertThat(response.stale()).isFalse();
		assertThat(response.fetchedAt()).isEqualTo(NOW);
		assertThat(response.days()).hasSize(2);
		Forecast expected = new Forecast(NOW, List.of(day(TODAY), day(TODAY.plusDays(1))));
		verify(this.queries).save(POINT, expected);
		verify(this.cache).put(KEY, expected, Duration.ofHours(3));
		verify(this.cache).endRefresh(KEY);
	}

	@Test
	void whenTheSourceFailsTheOldForecastIsShownAsOld() {
		Forecast old = fetched(Duration.ofHours(30), TODAY.minusDays(1), TODAY, TODAY.plusDays(1));
		given(this.queries.findNewest(KEY)).willReturn(Optional.of(old));
		sourceFails();

		ForecastResponse response = this.service.forDistrict(KANDY);

		assertThat(response.stale()).isTrue();
		assertThat(response.fetchedAt()).isEqualTo(old.fetchedAt());
		// Yesterday is over, so it is not shown as a forecast
		assertThat(response.days()).extracting(ForecastResponse.Day::date).containsExactly(TODAY, TODAY.plusDays(1));
		verify(this.cache).pause(KEY);
		verify(this.cache).endRefresh(KEY);
		verify(this.queries, never()).save(any(), any());
	}

	@Test
	void whenTheSourceFailsAndNothingIsSavedTheServiceIsUnavailable() {
		sourceFails();

		assertUnavailable();
	}

	@Test
	void aSavedForecastWithOnlyPastDaysIsNoForecast() {
		given(this.queries.findNewest(KEY))
			.willReturn(Optional.of(fetched(Duration.ofDays(9), TODAY.minusDays(2), TODAY.minusDays(1))));
		sourceFails();

		assertUnavailable();
	}

	@Test
	void duringThePauseTheSourceIsNotCalled() {
		given(this.queries.findNewest(KEY)).willReturn(Optional.of(fetched(Duration.ofHours(5), TODAY)));
		given(this.cache.isPaused(KEY)).willReturn(true);

		assertThat(this.service.forDistrict(KANDY).stale()).isTrue();

		verifyNoInteractions(this.source);
	}

	@Test
	void whileAnotherRequestRefreshesTheSavedForecastIsShown() {
		given(this.queries.findNewest(KEY)).willReturn(Optional.of(fetched(Duration.ofHours(5), TODAY)));
		given(this.cache.startRefresh(KEY)).willReturn(false);

		assertThat(this.service.forDistrict(KANDY).stale()).isTrue();

		verifyNoInteractions(this.source);
		verify(this.cache, never()).endRefresh(KEY);
	}

	@Test
	void whileAnotherRequestRefreshesAndNothingIsSavedTheSourceIsAsked() {
		given(this.cache.startRefresh(KEY)).willReturn(false);

		assertThat(this.service.forDistrict(KANDY).days()).hasSize(2);

		// The claim belongs to the other request
		verify(this.cache, never()).endRefresh(KEY);
	}

	@Test
	void afterMidnightInSriLankaYesterdayIsLeftOut() {
		// 19:00 UTC on the 20th is already 00:30 on the 21st in Sri Lanka
		Instant afterMidnight = Instant.parse("2026-12-20T19:00:00Z");
		given(this.cache.find(KEY)).willReturn(Optional
			.of(new Forecast(afterMidnight.minus(Duration.ofHours(1)), List.of(day(TODAY), day(TODAY.plusDays(1))))));

		ForecastResponse response = at(afterMidnight).forDistrict(KANDY);

		assertThat(response.days()).extracting(ForecastResponse.Day::date).containsExactly(TODAY.plusDays(1));
	}

	@Test
	void aPlotGetsTheForecastOfItsOwnPlaceButTheSourceNeverGetsTheExactOne() {
		plot(new PlotPlace(PLOT, "North", (short) KANDY, HILL, PLOT, "North"));

		ForecastResponse response = this.service.forPlot(PLOT, FARMER);

		assertThat(response.place()).isEqualTo(new ForecastPlace(PlaceKind.PLOT, PLOT, "North", null));
		assertThat(response.districtId()).isEqualTo(KANDY);
		verify(this.source).fetchDays(ROUNDED_HILL);
		verify(this.queries).save(eq(ROUNDED_HILL), any());
	}

	@Test
	void aPlotWithoutAPlaceUsesAnotherPlotOfTheFarmAndSaysSo() {
		plot(new PlotPlace(PLOT, "North", (short) KANDY, HILL, 8L, "South"));

		assertThat(this.service.forPlot(PLOT, FARMER).place())
			.isEqualTo(new ForecastPlace(PlaceKind.FARM_PLOT, PLOT, "North", "South"));
		verify(this.source).fetchDays(ROUNDED_HILL);
	}

	@Test
	void aFarmWithoutAnyPlaceUsesTheTown() {
		plot(new PlotPlace(PLOT, "North", (short) KANDY, null, null, null));

		assertThat(this.service.forPlot(PLOT, FARMER).place())
			.isEqualTo(new ForecastPlace(PlaceKind.DISTRICT_TOWN, PLOT, "North", null));
		verify(this.source).fetchDays(POINT);
	}

	@Test
	void aPlotOfSomeoneElseIsNotFound() {
		given(this.farms.findOwnedPlot(PLOT, FARMER)).willReturn(Optional.empty());

		assertThatExceptionOfType(NotFoundException.class).isThrownBy(() -> this.service.forPlot(PLOT, FARMER));
		verifyNoInteractions(this.source);
	}

	@Test
	void aMapPointHasNoDistrict() {
		given(this.cache.allowMapPoint(FARMER)).willReturn(true);
		given(this.cache.startRefresh(ROUNDED_HILL.gridKey())).willReturn(true);
		given(this.source.fetchDays(ROUNDED_HILL)).willReturn(List.of(day(TODAY)));

		ForecastResponse response = this.service.forMapPoint(HILL.latitude(), HILL.longitude(), FARMER);

		assertThat(response.districtId()).isNull();
		assertThat(response.place().kind()).isEqualTo(PlaceKind.MAP_POINT);
	}

	@Test
	void tooManyMapPointsAreRefused() {
		given(this.cache.allowMapPoint(FARMER)).willReturn(false);

		assertThatExceptionOfType(ApiException.class)
			.isThrownBy(() -> this.service.forMapPoint(HILL.latitude(), HILL.longitude(), FARMER))
			.satisfies((ex) -> assertThat(ex.code()).isEqualTo(ErrorCode.TOO_MANY_REQUESTS));
		verifyNoInteractions(this.source);
	}

	private void plot(PlotPlace place) {
		given(this.farms.findOwnedPlot(PLOT, FARMER))
			.willReturn(Optional.of(new PlotSummary(PLOT, 1, "North", new BigDecimal("76"), (short) KANDY)));
		given(this.farms.findPlotPlaces(List.of(PLOT))).willReturn(Map.of(PLOT, place));
		given(this.cache.startRefresh(ROUNDED_HILL.gridKey())).willReturn(true);
		given(this.source.fetchDays(ROUNDED_HILL)).willReturn(List.of(day(TODAY)));
	}

	private ForecastService at(Instant now) {
		return new ForecastService(this.cache, this.queries, this.source, this.farms, Clock.fixed(now, ZoneOffset.UTC));
	}

	private void sourceFails() {
		given(this.source.fetchDays(POINT)).willThrow(new WeatherSourceException("down"));
	}

	private void assertUnavailable() {
		assertThatExceptionOfType(ApiException.class).isThrownBy(() -> this.service.forDistrict(KANDY))
			.satisfies((ex) -> assertThat(ex.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
	}

	private static Forecast fetched(Duration ago, LocalDate... dates) {
		return new Forecast(NOW.minus(ago), Stream.of(dates).map(ForecastServiceTests::day).toList());
	}

	private static ForecastDay day(LocalDate date) {
		return new ForecastDay(date, new BigDecimal("20.7"), new BigDecimal("25.3"), new BigDecimal("2.7"), 75,
				new BigDecimal("10.4"), 89);
	}

}
