# Tests

How to write backend tests, and the [browser tests](#browser-tests) of whole journeys. The rules are in [rules/backend.md](rules/backend.md#tests):
JUnit 5, a real PostGIS database (never H2), and at least 75 % coverage per module.

## Pick the right kind of test

| Kind | When | How | Speed |
|------|------|-----|-------|
| Unit test | Business rules: area maths, offer quantity checks, status changes | Plain JUnit 5 class, `new` the class under test, Mockito for its helpers. No Spring. | Milliseconds |
| Module test | One module's services, repositories and the events it sends | `@ModuleTest` on a class in the module's package | Seconds (starts containers) |
| Integration test | Several modules together, security, the whole app | `@IntegrationTest` | Seconds (starts containers) |

Write most tests as unit tests. Use the database only when the rule lives in the database
(for example the quantity lock in ATC-061) or when you test a repository.

## The two annotations

Both live in `backend/src/test/java/lk/agritech/connect/` and start throw-away containers
from `TestcontainersConfiguration`: PostGIS (the same image as on the server, see
[infra/README.md](../infra/README.md#the-database-image)) and Valkey. The
database has the same two users as production (`agritech_migrator` for Flyway,
`agritech_app` for the application), so permission problems show up in tests.

**`@IntegrationTest`**: the whole application.

```java
@IntegrationTest
class OfferAcceptanceTests {

	@Autowired
	private OfferService offers;

	@Test
	void secondAcceptIsRejectedWhenNoQuantityIsLeft() {
		// ...
	}

}
```

**`@ModuleTest`**: only the module of the test's package, and `shared`. Put the class in that package,
for example `src/test/java/lk/agritech/connect/farms/`. See `FarmsModuleTests` for a
working example.

```java
package lk.agritech.connect.marketplace;

@ModuleTest
class MarketplaceModuleTests {

	@Test
	void completingAnOrderPublishesOrderCompleted(Scenario scenario) {
		scenario.stimulate(() -> orders.complete(orderId))
			.andWaitForEventOfType(OrderCompleted.class)
			.toArriveAndVerify(event -> assertThat(event.orderId()).isEqualTo(orderId));
	}

}
```

`Scenario` comes from Spring Modulith and checks events without a real listener module.

## Things to know
- **Docker must be running.** Tests start containers through Docker Desktop.
- **Containers start once per Spring setup.** All `@IntegrationTest` classes share one
  context. Adding `@MockitoBean`, `@TestPropertySource` or other annotations creates a new
  context with new containers, so use them only when you need them.
- **Keep test data fake.** No real names, phone numbers or farm locations (see
  [rules/README.md](rules/README.md)).
- **Clean up after yourself.** Delete rows you insert, or use `@Transactional` on the test
  so the changes roll back.

## Run tests and see coverage

In `backend/`:

| Command | What it does |
|---------|--------------|
| `./mvnw test` | Runs all tests |
| `./mvnw test -Dtest=FarmsModuleTests` | Runs one test class |
| `./mvnw verify` | Tests, format check and the JaCoCo coverage report |

After `./mvnw verify`, open `backend/target/site/jacoco/index.html` in a browser to see
coverage per package. SonarQube reads `target/site/jacoco/jacoco.xml` in CI.

## Browser tests

Playwright opens a real browser and uses the website like a person does (ATC-105). The test in
`frontend/e2e/` has a farmer and a buyer signed in at the same time: sign up, farm, plot, crop, cost,
harvest, listing, offer, order, completed sale and income. It runs at phone and desktop size. It also
checks that the server never sends the farmer's name, email, phone, village or exact place to the buyer.

The app for these tests is separate from the one you develop with: its own database, at
<http://localhost:3100>, with the made-up passwords of `.env.example`. Docker must be running.

In `backend/`, once and after every API change: `./mvnw test -Dtest=OpenApiDocsTests`. Then in `frontend/`:

| Command | What it does |
|---------|--------------|
| `npx playwright install chromium` | Downloads the test browser (only once) |
| `npm run e2e:up` | Builds and starts the app. Run it again after you change code |
| `npm run test:e2e` | Runs the tests |
| `npm run test:e2e -- --headed --project=phone` | Shows the browser while the test runs |
| `npm run e2e:down` | Stops this app and deletes its database |

After a failure, `npx playwright show-trace <trace.zip>` shows every step with pictures. The file is in
`frontend/test-results/`.

- The tests find buttons and fields by their English text. When you change such a text, change the test too.
- Every run makes new people and a new crop, so you can run it again without cleaning up.
- Keep these tests few: only whole journeys. Rules and single screens belong in the faster tests.

## Load test

50 made-up people use the whole app at the same time (ATC-104). It is started by hand on GitHub, not in every pull
request: [load-tests/README.md](../load-tests/README.md).
