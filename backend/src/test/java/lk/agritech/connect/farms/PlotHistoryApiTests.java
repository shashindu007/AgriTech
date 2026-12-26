package lk.agritech.connect.farms;

import java.io.UnsupportedEncodingException;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The change history of a plot (ATC-015). Made-up farmers and plots only. */
@IntegrationTest
@AutoConfigureMockMvc
class PlotHistoryApiTests {

	private static final String PLOTS = "/api/farms/plots";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData data;

	private long me;

	private long myFarm;

	@BeforeEach
	void createFarm() {
		this.data = new FarmsTestData(this.jdbc);
		this.data.deleteAll();
		this.me = this.data.farmer();
		this.myFarm = this.data.farm(this.me, "Hill Farm");
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void aNewPlotStartsWithTheDayItWasAdded() {
		long plot = add("North Field");

		MvcTestResult history = send(HttpMethod.GET, changes(plot), null, this.me);

		assertThat(history).hasStatusOk();
		assertThat(history).bodyJson().extractingPath("$.length()").isEqualTo(1);
		assertThat(history).bodyJson().extractingPath("$[0].kind").isEqualTo("ADDED");
		assertThat(history).bodyJson().extractingPath("$[0].field").isNull();
		assertThat(history).bodyJson().extractingPath("$[0].changedAt").isNotNull();
	}

	@Test
	void eachChangeShowsTheValueBeforeAndAfterNewestFirst() {
		long plot = add("North Field");

		assertThat(send(HttpMethod.PUT, PLOTS + "/" + plot, """
				{"name": "North Field 2", "areaValue": 2.5, "areaUnitCode": "ACRE",
				 "conditions": {"soilType": "LOAMY"}}""", this.me)).hasStatusOk();
		MvcTestResult history = send(HttpMethod.GET, changes(plot), null, this.me);

		assertThat(history).bodyJson().extractingPath("$.length()").isEqualTo(4);
		assertThat(history).bodyJson().extractingPath("$[0].field").isEqualTo("NAME");
		assertThat(history).bodyJson().extractingPath("$[0].oldValue").isEqualTo("North Field");
		assertThat(history).bodyJson().extractingPath("$[0].newValue").isEqualTo("North Field 2");
		assertThat(history).bodyJson().extractingPath("$[1].field").isEqualTo("AREA");
		assertThat(history).bodyJson().extractingPath("$[1].oldValue").isEqualTo("1 ACRE");
		assertThat(history).bodyJson().extractingPath("$[1].newValue").isEqualTo("2.5 ACRE");
		assertThat(history).bodyJson().extractingPath("$[2].field").isEqualTo("SOIL_TYPE");
		assertThat(history).bodyJson().extractingPath("$[2].oldValue").isNull();
		assertThat(history).bodyJson().extractingPath("$[2].newValue").isEqualTo("LOAMY");
		assertThat(history).bodyJson().extractingPath("$[3].kind").isEqualTo("ADDED");
		// One save: the same time on each of its changes
		String body = text(history);
		assertThat(JsonPath.<String>read(body, "$[0].changedAt"))
			.isEqualTo(JsonPath.<String>read(body, "$[2].changedAt"));
	}

	@Test
	void aSaveWithoutAChangeAddsNothing() {
		long plot = add("North Field");

		assertThat(send(HttpMethod.PUT, PLOTS + "/" + plot, """
				{"name": "North Field", "areaValue": 1, "areaUnitCode": "ACRE"}""", this.me)).hasStatusOk();

		assertThat(send(HttpMethod.GET, changes(plot), null, this.me)).bodyJson()
			.extractingPath("$.length()")
			.isEqualTo(1);
	}

	@Test
	void aSaveThatFailsLeavesNoHistory() {
		long plot = add("North Field");
		add("South Field");

		assertThat(send(HttpMethod.PUT, PLOTS + "/" + plot, """
				{"name": "South Field", "areaValue": 3, "areaUnitCode": "ACRE"}""", this.me))
			.hasStatus(HttpStatus.CONFLICT);

		assertThat(send(HttpMethod.GET, changes(plot), null, this.me)).bodyJson()
			.extractingPath("$.length()")
			.isEqualTo(1);
	}

	@Test
	void thePlaceIsNeverInTheHistory() {
		long plot = add("North Field");

		send(HttpMethod.PUT, PLOTS + "/" + plot, """
				{"name": "North Field", "areaValue": 1, "areaUnitCode": "ACRE",
				 "location": {"latitude": 7.2917, "longitude": 80.6417}}""", this.me);
		MvcTestResult history = send(HttpMethod.GET, changes(plot), null, this.me);

		assertThat(history).bodyJson().extractingPath("$[0].field").isEqualTo("LOCATION");
		assertThat(history).bodyJson().extractingPath("$[0].oldValue").isNull();
		assertThat(history).bodyJson().extractingPath("$[0].newValue").isEqualTo("SET");
		assertThat(text(history)).doesNotContain("7.29", "80.64");
		assertThat(this.jdbc.queryForObject(
				"select count(*) from plot_changes where old_value like '%7.29%' or new_value like '%7.29%'",
				Integer.class))
			.isZero();
	}

	@Test
	void theDatabaseRefusesCoordinatesInTheHistory() {
		long plot = this.data.plot(this.myFarm, "Old plot");

		assertThatThrownBy(() -> this.jdbc.update("""
				insert into plot_changes (plot_id, changed_by, kind, field, new_value)
				values (?, ?, 'CHANGED', 'LOCATION', '7.2917, 80.6417')""", plot, this.me))
			.hasMessageContaining("plot_changes_location_check");
	}

	@Test
	void removingAPlotIsRecordedAndItsHistoryIsThenGone() {
		long plot = add("North Field");

		assertThat(send(HttpMethod.DELETE, PLOTS + "/" + plot, null, this.me)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(this.jdbc.queryForList("select kind from plot_changes where plot_id = ? order by id", String.class,
				plot))
			.containsExactly("ADDED", "REMOVED");
		assertThat(send(HttpMethod.GET, changes(plot), null, this.me)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void anotherFarmerCannotSeeTheHistory() {
		long plot = add("North Field");
		long someoneElse = this.data.farmer();

		assertThat(send(HttpMethod.GET, changes(plot), null, someoneElse)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void onlyFarmersMayAsk() {
		long plot = add("North Field");

		MvcTestResult buyer = this.mvc.get()
			.uri(changes(plot))
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(this.me, Set.of("BUYER")).value())
			.exchange();
		MvcTestResult nobody = this.mvc.get().uri(changes(plot)).exchange();

		assertThat(buyer).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(nobody).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private long add(String name) {
		MvcTestResult created = send(HttpMethod.POST, PLOTS, """
				{"farmId": %d, "name": "%s", "areaValue": 1, "areaUnitCode": "ACRE"}""".formatted(this.myFarm, name),
				this.me);
		assertThat(created).hasStatus(HttpStatus.CREATED);
		return JsonPath.<Number>read(text(created), "$.id").longValue();
	}

	private static String changes(long plotId) {
		return PLOTS + "/" + plotId + "/changes";
	}

	private MvcTestResult send(HttpMethod method, String path, String body, long userId) {
		var request = this.mvc.method(method)
			.uri(path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of("FARMER")).value());
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON).content(body) : request).exchange();
	}

	private static String text(MvcTestResult result) {
		try {
			return result.getResponse().getContentAsString();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
