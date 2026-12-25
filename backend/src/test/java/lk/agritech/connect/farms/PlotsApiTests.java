package lk.agritech.connect.farms;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The plots on a farmer's farms (ATC-010), and what other modules get from
 * {@link FarmsApi}: real tokens, the whole security filter chain and a real database.
 */
@IntegrationTest
@AutoConfigureMockMvc
class PlotsApiTests {

	private static final String PLOTS = "/api/farms/plots";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private FarmsApi farmsApi;

	private FarmsTestData data;

	private long me;

	private long myFarm;

	private long someoneElse;

	private long theirFarm;

	@BeforeEach
	void createFarms() {
		this.data = new FarmsTestData(this.jdbc);
		this.data.deleteAll();
		this.me = this.data.farmer();
		this.myFarm = this.data.farm(this.me, "Hill Farm");
		this.someoneElse = this.data.farmer();
		this.theirFarm = this.data.farm(this.someoneElse, "Other Farm");
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(PLOTS).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void onlyFarmersHavePlots() {
		MvcTestResult result = this.mvc.get()
			.uri(PLOTS)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(this.me, Set.of("BUYER")).value())
			.exchange();

		assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void addsAPlotAndKeepsTheAreaInSquareMetres() {
		MvcTestResult result = create(this.myFarm, " North Field ", "2.5", "acre");

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("North Field");
		assertThat(result).bodyJson().extractingPath("$.farmId").isEqualTo((int) this.myFarm);
		assertThat(result).bodyJson().extractingPath("$.areaValue").isEqualTo(2.5);
		assertThat(result).bodyJson().extractingPath("$.areaUnitCode").isEqualTo("ACRE");
		// 2.5 x 4,046.86
		assertThat(result).bodyJson().extractingPath("$.areaSqM").isEqualTo(10117.15);
	}

	@Test
	void perchesAreConvertedToo() {
		long plotId = idOf(create(this.myFarm, "Home Garden", "20", "PERCH"));

		// 20 x 25.292875, the same as an eighth of an acre
		assertThat(this.data.areaSqM(plotId)).isEqualByComparingTo(new BigDecimal("505.86"));
	}

	@Test
	void anAcreIsExactly160Perches() {
		long perches = idOf(create(this.myFarm, "In Perches", "160", "PERCH"));
		long acre = idOf(create(this.myFarm, "In Acres", "1", "ACRE"));

		assertThat(this.data.areaSqM(perches)).isEqualByComparingTo(this.data.areaSqM(acre));
	}

	/** The migration of ATC-013 also corrects the plots saved with the rounded factor. */
	@Test
	void theCorrectedPerchFactorAlsoCorrectsOldPlots() {
		long perches = this.data.plot(this.myFarm, "Old Plot");
		long acre = this.data.plot(this.myFarm, "Other Plot");
		this.jdbc.update("update plots set area_value = 20, area_unit_id = 3, area_sq_m = 505.80 where id = ?",
				perches);

		new ResourceDatabasePopulator(
				new ClassPathResource("db/migration/V202612232300__shared_correct_perch_factor.sql"))
			.execute(this.jdbc.getDataSource());

		assertThat(this.data.areaSqM(perches)).isEqualByComparingTo(new BigDecimal("505.86"));
		assertThat(this.data.areaSqM(acre)).isEqualByComparingTo(new BigDecimal("4046.86"));
		assertThat(get(PLOTS + "/" + perches)).bodyJson().extractingPath("$.areaValue").isEqualTo(20.0);
	}

	@Test
	void aWeightUnitIsNotAnArea() {
		MvcTestResult result = create(this.myFarm, "North Field", "2", "KG");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("areaUnitCode");
	}

	@Test
	void aDeactivatedUnitIsNotAcceptedForNewChoicesButOldPlotsKeepIt() {
		long old = this.data.plot(this.myFarm, "Old Plot");
		this.jdbc.update("update units set is_active = false where code = 'ACRE'");
		try {
			assertThat(get("/api/farms/form-options")).bodyJson()
				.extractingPath("$.areaUnits[0].active")
				.isEqualTo(false);
			assertThat(create(this.myFarm, "New Plot", "1", "ACRE")).hasStatus(HttpStatus.BAD_REQUEST);
			// Changing a plot to the deactivated unit is refused too
			long other = this.data.plot(this.myFarm, "Other Plot");
			this.jdbc.update("update plots set area_unit_id = 2 where id = ?", other);
			assertThat(send(HttpMethod.PUT, PLOTS + "/" + other, """
					{"name": "Other Plot", "areaValue": 1, "areaUnitCode": "ACRE"}
					""")).hasStatus(HttpStatus.BAD_REQUEST);

			// A plot already in acres keeps it when only its name changes
			assertThat(send(HttpMethod.PUT, PLOTS + "/" + old, """
					{"name": "Renamed Plot", "areaValue": 1, "areaUnitCode": "ACRE"}
					""")).hasStatus(HttpStatus.OK);
		}
		finally {
			this.jdbc.update("update units set is_active = true");
		}
	}

	@Test
	void listsEachBadField() {
		MvcTestResult result = send(HttpMethod.POST, PLOTS, """
				{"name": "", "areaValue": 0}
				""");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.contains("farmId", "name", "areaValue", "areaUnitCode");
	}

	@Test
	void tooManyDecimalsOrTooLargeAnAreaIsRefused() {
		assertThat(create(this.myFarm, "A", "1.2345", "ACRE")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(create(this.myFarm, "B", "1000001", "SQ_M")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anAreaThatRoundsToNothingIsAFieldErrorNotAServerError() {
		MvcTestResult result = create(this.myFarm, "Tiny", "0.001", "SQ_M");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("areaValue");
	}

	@Test
	void aPlotCannotBeAddedToSomeoneElsesFarm() {
		MvcTestResult result = create(this.theirFarm, "Sneaky", "1", "ACRE");

		assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.jdbc.queryForObject("select count(*) from plots", Integer.class)).isZero();
	}

	@Test
	void twoPlotsOnAFarmCannotShareAName() {
		this.data.plot(this.myFarm, "north field");

		assertThat(create(this.myFarm, "North Field", "1", "ACRE")).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void listsOnlyMyPlotsAndCanFilterByFarm() {
		long otherFarm = this.data.farm(this.me, "River Farm");
		this.data.plot(this.myFarm, "North");
		this.data.plot(otherFarm, "South");
		this.data.plot(this.theirFarm, "Theirs");

		assertThat(get(PLOTS)).bodyJson().extractingPath("$[*].name").asArray().containsExactly("North", "South");
		assertThat(get(PLOTS + "?farmId=" + otherFarm)).bodyJson()
			.extractingPath("$[*].name")
			.asArray()
			.containsExactly("South");
		assertThat(get(PLOTS + "?farmId=" + this.theirFarm)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void someoneElsesPlotIsNotFoundEverywhere() {
		long theirs = this.data.plot(this.theirFarm, "Theirs");

		assertThat(get(PLOTS + "/" + theirs)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.PUT, PLOTS + "/" + theirs, """
				{"name": "Mine now", "areaValue": 1, "areaUnitCode": "ACRE"}
				""")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.DELETE, PLOTS + "/" + theirs, null)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.jdbc.queryForObject("select name from plots where id = ?", String.class, theirs))
			.isEqualTo("Theirs");
	}

	@Test
	void changesMyPlotAndItsArea() {
		long plotId = this.data.plot(this.myFarm, "North");

		MvcTestResult result = send(HttpMethod.PUT, PLOTS + "/" + plotId, """
				{"name": "North Field", "areaValue": 1, "areaUnitCode": "HECTARE"}
				""");

		assertThat(result).hasStatus(HttpStatus.OK);
		assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("North Field");
		assertThat(result).bodyJson().extractingPath("$.areaSqM").isEqualTo(10000.0);
	}

	@Test
	void renamingToAnotherPlotsNameIs409() {
		this.data.plot(this.myFarm, "North");
		long south = this.data.plot(this.myFarm, "South");

		assertThat(send(HttpMethod.PUT, PLOTS + "/" + south, """
				{"name": "NORTH", "areaValue": 1, "areaUnitCode": "ACRE"}
				""")).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void removingAPlotArchivesItAndFreesItsName() {
		long plotId = this.data.plot(this.myFarm, "North");

		assertThat(send(HttpMethod.DELETE, PLOTS + "/" + plotId, null)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(this.jdbc.queryForObject("select archived_at is not null from plots where id = ?", Boolean.class,
				plotId))
			.isTrue();
		assertThat(get(PLOTS)).bodyJson().extractingPath("$.length()").isEqualTo(0);
		assertThat(get(PLOTS + "/" + plotId)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.DELETE, PLOTS + "/" + plotId, null)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(create(this.myFarm, "North", "1", "ACRE")).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void changesOfAPlotAreInTheAuditHistory() {
		long plotId = idOf(create(this.myFarm, "North", "1", "ACRE"));
		String path = PLOTS + "/" + plotId;
		String changed = "{\"name\": \"North\", \"areaValue\": 160, \"areaUnitCode\": \"PERCH\"}";

		assertThat(send(HttpMethod.PUT, path, changed)).hasStatusOk();
		// Saved again without a change
		assertThat(send(HttpMethod.PUT, path, changed)).hasStatusOk();
		send(HttpMethod.DELETE, path, null);

		List<AuditTestRows.Row> rows = new AuditTestRows(this.jdbc).of("plots", plotId);
		assertThat(rows).extracting(AuditTestRows.Row::action).containsExactly("PLOT_CHANGED", "PLOT_ARCHIVED");
		assertThat(rows.getFirst().actorId()).isEqualTo(this.me);
		assertThat(rows.getFirst().before()).contains("\"areaUnitCode\": \"ACRE\"");
		// Before and after have the same fields, so they are easy to compare
		assertThat(rows.getFirst().after()).doesNotContain("\"plot\"");
		assertThat(rows.getFirst().after()).contains("\"areaUnitCode\": \"PERCH\"", "\"locationChanged\": false");
	}

	@Test
	void otherModulesSeeOnlyTheOwnersPlotsInUse() {
		long north = this.data.plot(this.myFarm, "North");
		long archived = this.data.plot(this.myFarm, "Old");
		this.jdbc.update("update plots set archived_at = now() where id = ?", archived);
		long theirs = this.data.plot(this.theirFarm, "Theirs");

		assertThat(this.farmsApi.findOwnedPlot(north, this.me)).hasValueSatisfying((plot) -> {
			assertThat(plot.farmId()).isEqualTo(this.myFarm);
			assertThat(plot.name()).isEqualTo("North");
			assertThat(plot.areaSqM()).isEqualByComparingTo("4046.86");
			assertThat(plot.districtId()).isEqualTo((short) 4);
		});
		assertThat(this.farmsApi.findOwnedPlot(theirs, this.me)).isEmpty();
		assertThat(this.farmsApi.findOwnedPlot(archived, this.me)).isEmpty();
		assertThat(this.farmsApi.findOwnedPlots(this.me)).extracting(PlotSummary::id).containsExactly(north);
	}

	@Test
	void theHistoryOfOtherModulesAlsoSeesTheOwnersRemovedPlots() {
		long north = this.data.plot(this.myFarm, "North");
		long removed = this.data.plot(this.myFarm, "Old");
		this.jdbc.update("update plots set archived_at = now() where id = ?", removed);
		this.data.plot(this.theirFarm, "Theirs");

		assertThat(this.farmsApi.findOwnedPlotsWithRemoved(this.me))
			.containsExactly(new OwnedPlot(north, "North", false), new OwnedPlot(removed, "Old", true));
	}

	private MvcTestResult create(long farmId, String name, String area, String unit) {
		return send(HttpMethod.POST, PLOTS, """
				{"farmId": %d, "name": "%s", "areaValue": %s, "areaUnitCode": "%s"}
				""".formatted(farmId, name, area, unit));
	}

	private long idOf(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return this.jdbc.queryForObject("select max(id) from plots", Long.class);
	}

	private MvcTestResult get(String uri) {
		return send(HttpMethod.GET, uri, null);
	}

	private MvcTestResult send(HttpMethod method, String uri, String body) {
		var request = this.mvc.method(method)
			.uri(uri)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(this.me, Set.of("FARMER")).value());
		if (body != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return request.exchange();
	}

}
