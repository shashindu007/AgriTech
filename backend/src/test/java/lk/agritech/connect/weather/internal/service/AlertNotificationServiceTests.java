package lk.agritech.connect.weather.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotOwner;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.notifications.SendResult;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import lk.agritech.connect.weather.internal.domain.AlertCondition;
import lk.agritech.connect.weather.internal.repository.AlertQueries;
import lk.agritech.connect.weather.internal.repository.AlertQueries.AlertRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/** Which notifications the farmers get (ATC-038). Made-up farms, crops and weather. */
class AlertNotificationServiceTests {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 30);

	private static final long HILL_FARM = 10;

	private static final long LOW_FARM = 20;

	private final List<AlertRow> open = new ArrayList<>();

	private final List<ActiveCrop> active = new ArrayList<>();

	private final Map<Long, PlotOwner> owners = new HashMap<>();

	private final List<NewNotification> sent = new ArrayList<>();

	private long failingUser;

	private AlertNotificationService service;

	@BeforeEach
	void createService() {
		AlertQueries alerts = mock(AlertQueries.class);
		CropCyclesApi crops = mock(CropCyclesApi.class);
		FarmsApi farms = mock(FarmsApi.class);
		NotificationsApi notifications = mock(NotificationsApi.class);
		// 30 Dec in Sri Lanka, still 29 Dec in UTC
		given(alerts.findAllOpen(TODAY)).willReturn(this.open);
		given(crops.findAllActive()).willReturn(this.active);
		given(farms.findPlotOwners(anyCollection())).willReturn(this.owners);
		given(notifications.send(any())).willAnswer((call) -> send(call.getArgument(0)));
		this.service = new AlertNotificationService(alerts, crops, farms, notifications,
				mock(PlatformTransactionManager.class),
				Clock.fixed(Instant.parse("2026-12-29T20:00:00Z"), ZoneOffset.UTC));
	}

	@Test
	void fiveBedsOfOneCropAreOneMessage() {
		for (long plot = 1; plot <= 5; plot++) {
			growing(plot, HILL_FARM, 1, "Beans");
			rain(plot, 1, TODAY);
		}

		this.service.sendNew();

		assertThat(this.sent).singleElement().satisfies((message) -> {
			assertThat(message.userId()).isEqualTo(1);
			assertThat(message.type()).isEqualTo(NotificationType.WEATHER_ALERT);
			assertThat(message.eventKey()).isEqualTo("weather:10:HEAVY_RAIN:2026-12-30");
			assertThat(message.link()).isEqualTo("/weather?plotId=1&alert=HEAVY_RAIN:2026-12-30");
			// Exactly these: nothing about where the farm is
			assertThat(message.params()).isEqualTo(Map.of("riskEn", "Risk of heavy rain", "riskSi", "තද වැසි අවදානමක්",
					"date", "2026-12-30", "farm", "Farm 10", "cropEn", "Beans", "cropSi", "බෝග", "moreCrops", "0"));
		});
	}

	@Test
	void otherCropsAreCounted() {
		growing(1, HILL_FARM, 1, "Beans");
		growing(2, HILL_FARM, 2, "Carrot");
		growing(3, HILL_FARM, 3, "Leeks");
		growing(4, HILL_FARM, 1, "Beans");
		for (long plot = 1; plot <= 4; plot++) {
			rain(plot, 1, TODAY);
		}

		this.service.sendNew();

		assertThat(this.sent).singleElement()
			.satisfies((message) -> assertThat(message.params()).containsEntry("cropEn", "Beans")
				.containsEntry("moreCrops", "2"));
	}

	@Test
	void everyFarmAndEveryDayHasItsOwnMessage() {
		growing(1, HILL_FARM, 1, "Beans");
		growing(2, LOW_FARM, 1, "Beans");
		rain(1, 1, TODAY);
		rain(2, 1, TODAY);
		rain(1, 1, TODAY.plusDays(1));
		rain(1, 1, TODAY.plusDays(2));

		this.service.sendNew();

		assertThat(this.sent).extracting(NewNotification::eventKey)
			.containsExactlyInAnyOrder("weather:10:HEAVY_RAIN:2026-12-30", "weather:20:HEAVY_RAIN:2026-12-30",
					"weather:10:HEAVY_RAIN:2026-12-31", "weather:10:HEAVY_RAIN:2027-01-01");
	}

	@Test
	void twoRulesForTheSameRiskAreOneMessage() {
		growing(1, HILL_FARM, 1, "Beans");
		rain(1, 1, TODAY);
		rain(1, 9, TODAY);

		this.service.sendNew();

		assertThat(this.sent).hasSize(1);
	}

	@Test
	void aFinishedCropAndARemovedPlotGiveNoMessage() {
		growing(1, HILL_FARM, 1, "Beans");
		growing(2, LOW_FARM, 1, "Beans");
		rain(1, 1, TODAY);
		rain(2, 1, TODAY);
		this.active.removeIf((crop) -> crop.plotId() == 1);
		this.owners.remove(2L);

		this.service.sendNew();

		assertThat(this.sent).isEmpty();
	}

	@Test
	void oneThatFailsDoesNotStopTheOthers() {
		growing(1, HILL_FARM, 1, "Beans");
		growing(2, LOW_FARM, 1, "Beans");
		rain(1, 1, TODAY);
		rain(2, 1, TODAY);
		this.failingUser = 1;

		assertThatIllegalStateException().isThrownBy(this.service::sendNew).withMessageStartingWith("1 weather");

		assertThat(this.sent).extracting(NewNotification::userId).containsExactly(2L);
	}

	private SendResult send(NewNotification notification) {
		if (notification.userId() == this.failingUser) {
			throw new IllegalArgumentException("made-up problem");
		}
		this.sent.add(notification);
		return SendResult.SENT;
	}

	/** One crop on this plot. The cycle has the ID of the plot. */
	private void growing(long plotId, long farmId, int cropId, String crop) {
		this.active.add(new ActiveCrop(plotId, plotId, cropId, new TranslatedNames(crop, "බෝග", null), "GROWING"));
		this.owners.put(plotId, new PlotOwner(plotId, farmId, "Farm " + farmId, farmId / 10));
	}

	private void rain(long plotId, int ruleId, LocalDate date) {
		this.open.add(new AlertRow(this.open.size() + 1, plotId, plotId, ruleId, AlertCondition.HEAVY_RAIN,
				"Risk of heavy rain", "තද වැසි අවදානමක්", null, date, new BigDecimal("62.5"), Instant.EPOCH));
	}

}
