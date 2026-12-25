package lk.agritech.connect.farms;

import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

/** The area of a plot from its length and width (ATC-012). */
@IntegrationTest
@AutoConfigureMockMvc
class PlotMeasurementsApiTests {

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

	@ParameterizedTest
	@CsvSource({ "30, 20, METRE, ACRE, 0.148, 600.0", "100, 50, FOOT, SQ_M, 464.52, 464.52",
			"12.5, 0.5, METRE, SQ_M, 6.25, 6.25" })
	void theServerCalculatesTheArea(String length, String width, String lengthUnit, String areaUnit, double area,
			double squareMetres) {
		MvcTestResult result = create("null", measurements(length, width, lengthUnit), areaUnit);

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.areaMethod").isEqualTo("LENGTH_WIDTH");
		assertThat(result).bodyJson().extractingPath("$.areaValue").isEqualTo(area);
		assertThat(result).bodyJson().extractingPath("$.areaSqM").isEqualTo(squareMetres);
		assertThat(result).bodyJson().extractingPath("$.measurements.unit").isEqualTo(lengthUnit);
		assertThat(result).bodyJson()
			.extractingPath("$.measurements.length")
			.asNumber()
			.satisfies((saved) -> assertThat(saved.doubleValue()).isEqualTo(Double.parseDouble(length)));
	}

	@Test
	void anEnteredAreaHasNoMeasurements() {
		MvcTestResult result = create("2.5", "null", "ACRE");

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.areaMethod").isEqualTo("ENTERED");
		assertThat(result).bodyJson().extractingPath("$.measurements").isNull();
	}

	@Test
	void theMethodCanBeChanged() {
		String plot = PLOTS + "/" + idOf(create("null", measurements("30", "20", "METRE"), "ACRE"));

		MvcTestResult entered = send(HttpMethod.PUT, plot, body("0.2", "null", "ACRE"));
		assertThat(entered).hasStatusOk().bodyJson().extractingPath("$.areaMethod").isEqualTo("ENTERED");
		assertThat(entered).bodyJson().extractingPath("$.measurements").isNull();

		MvcTestResult measured = send(HttpMethod.PUT, plot, body("null", measurements("10", "10", "METRE"), "SQ_M"));
		assertThat(measured).hasStatusOk().bodyJson().extractingPath("$.areaSqM").isEqualTo(100.0);
	}

	@ParameterizedTest
	@CsvSource({ "0, 20, measurements.length", "30, 0, measurements.width", "-30, 20, measurements.length",
			"30, -1, measurements.width", "null, 20, measurements.length", "30, 1.2345, measurements.width",
			"10001, 20, measurements.length" })
	void aLengthOrWidthThatIsNotAboveZeroIsA400(String length, String width, String field) {
		assertRefused(create("null", measurements(length, width, "METRE"), "ACRE"), field);
	}

	@Test
	void aLengthThatIsNotANumberIsA400() {
		assertThat(create("null", measurements("\"long\"", "20", "METRE"), "ACRE")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(this.jdbc.queryForObject("select count(*) from plots", Integer.class)).isZero();
	}

	@Test
	void thereMustBeOneAreaAndOnlyOne() {
		assertRefused(create("null", "null", "ACRE"), "areaValue");
		assertRefused(create("1", measurements("30", "20", "METRE"), "ACRE"), "areaValue");
	}

	@Test
	void theAreaMustFitTheUnit() {
		assertRefused(create("null", measurements("1", "1", "METRE"), "HECTARE"), "areaUnitCode");
		assertRefused(create("null", measurements("10000", "10000", "METRE"), "SQ_M"), "areaUnitCode");
		assertRefused(create("null", measurements("0.001", "0.001", "METRE"), "SQ_M"), "areaUnitCode");
	}

	private void assertRefused(MvcTestResult result, String field) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
		assertThat(this.jdbc.queryForObject("select count(*) from plots", Integer.class)).isZero();
	}

	private MvcTestResult create(String area, String measurements, String areaUnit) {
		return send(HttpMethod.POST, PLOTS,
				body(area, measurements, areaUnit).replaceFirst("\\{", "{\"farmId\": " + this.myFarm + ", "));
	}

	private static String body(String area, String measurements, String areaUnit) {
		return "{\"name\": \"North Field\", \"areaValue\": %s, \"areaUnitCode\": \"%s\", \"measurements\": %s}"
			.formatted(area, areaUnit, measurements);
	}

	private static String measurements(String length, String width, String unit) {
		return "{\"length\": %s, \"width\": %s, \"unit\": \"%s\"}".formatted(length, width, unit);
	}

	private MvcTestResult send(HttpMethod method, String path, String body) {
		return this.mvc.method(method)
			.uri(path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(this.me, Set.of("FARMER")).value())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private static long idOf(MvcTestResult result) {
		try {
			return JsonPath.<Number>read(result.getResponse().getContentAsString(), "$.id").longValue();
		}
		catch (java.io.UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
