package lk.agritech.connect.farms;

import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.audit.AuditTestRows;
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

/** Soil, irrigation and water source of a plot (ATC-014). */
@IntegrationTest
@AutoConfigureMockMvc
class PlotConditionsApiTests {

	private static final String PLOTS = "/api/farms/plots";

	private static final String PADDY = """
			{"soilType": "ALLUVIAL", "irrigation": "FLOOD", "waterSource": "TANK"}""";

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
	void aNewPlotKeepsItsSoilAndWater() {
		MvcTestResult created = send(HttpMethod.POST, PLOTS, create("Paddy field", PADDY));

		assertThat(created).hasStatus(HttpStatus.CREATED);
		assertThat(created).bodyJson().extractingPath("$.conditions.soilType").isEqualTo("ALLUVIAL");
		assertThat(created).bodyJson().extractingPath("$.conditions.irrigation").isEqualTo("FLOOD");
		assertThat(created).bodyJson().extractingPath("$.conditions.waterSource").isEqualTo("TANK");
		assertThat(send(HttpMethod.GET, PLOTS + "/" + id(created), null)).bodyJson()
			.extractingPath("$.conditions.waterSource")
			.isEqualTo("TANK");
	}

	@Test
	void eachOneIsOptional() {
		MvcTestResult none = send(HttpMethod.POST, PLOTS, create("Home garden", "null"));
		MvcTestResult some = send(HttpMethod.POST, PLOTS, create("Chilli plot", """
				{"soilType": "RED_EARTH", "irrigation": null}"""));

		assertThat(none).hasStatus(HttpStatus.CREATED);
		assertThat(none).bodyJson().extractingPath("$.conditions.soilType").isNull();
		assertThat(none).bodyJson().extractingPath("$.conditions.irrigation").isNull();
		assertThat(some).bodyJson().extractingPath("$.conditions.soilType").isEqualTo("RED_EARTH");
		assertThat(some).bodyJson().extractingPath("$.conditions.waterSource").isNull();
	}

	@Test
	void aChangeReplacesThemAndTheHistoryShowsIt() {
		long plot = id(send(HttpMethod.POST, PLOTS, create("Paddy field", PADDY)));

		MvcTestResult changed = send(HttpMethod.PUT, PLOTS + "/" + plot, update("""
				{"soilType": "ALLUVIAL", "irrigation": "SPRINKLER", "waterSource": "TUBE_WELL"}"""));

		assertThat(changed).hasStatusOk();
		assertThat(changed).bodyJson().extractingPath("$.conditions.irrigation").isEqualTo("SPRINKLER");
		assertThat(new AuditTestRows(this.jdbc).of("plots", plot)).singleElement().satisfies((row) -> {
			assertThat(row.before()).contains("\"irrigation\": \"FLOOD\"", "\"waterSource\": \"TANK\"");
			assertThat(row.after()).contains("\"irrigation\": \"SPRINKLER\"", "\"waterSource\": \"TUBE_WELL\"");
		});
	}

	@Test
	void leavingThemOutOfAChangeRemovesThem() {
		long plot = id(send(HttpMethod.POST, PLOTS, create("Paddy field", PADDY)));

		MvcTestResult changed = send(HttpMethod.PUT, PLOTS + "/" + plot, update("null"));

		assertThat(changed).hasStatusOk();
		assertThat(changed).bodyJson().extractingPath("$.conditions.soilType").isNull();
		assertThat(this.jdbc.queryForObject("select water_source from plots where id = ?", String.class, plot))
			.isNull();
	}

	@Test
	void aCodeThatIsNotInTheListIsRefused() {
		MvcTestResult wrong = send(HttpMethod.POST, PLOTS, create("Paddy field", """
				{"soilType": "MUD"}"""));

		assertThat(wrong).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(this.jdbc.queryForObject("select count(*) from plots", Integer.class)).isZero();
	}

	@Test
	void theDatabaseRefusesAnUnknownCodeToo() {
		long plot = this.data.plot(this.myFarm, "Old plot");

		assertThatThrownBy(() -> this.jdbc.update("update plots set irrigation = 'MAGIC' where id = ?", plot))
			.hasMessageContaining("plots_irrigation_check");
	}

	private static String create(String name, String conditions) {
		return """
				{"farmId": %s, "name": "%s", "areaValue": 1, "areaUnitCode": "ACRE", "conditions": %s}
				""".formatted("%d", name, conditions);
	}

	private String update(String conditions) {
		return """
				{"name": "Paddy field", "areaValue": 1, "areaUnitCode": "ACRE", "conditions": %s}
				""".formatted(conditions);
	}

	private MvcTestResult send(HttpMethod method, String path, String body) {
		var request = this.mvc.method(method)
			.uri(path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(this.me, Set.of("FARMER")).value());
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON)
			.content(body.replace("%d", String.valueOf(this.myFarm))) : request).exchange();
	}

	private static long id(MvcTestResult result) {
		try {
			return JsonPath.<Number>read(result.getResponse().getContentAsString(), "$.id").longValue();
		}
		catch (java.io.UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
