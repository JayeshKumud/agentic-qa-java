# agentic-qa-java

A Java test automation framework for **API, UI and end-to-end** tests, written as plain-English Cucumber
scenarios. One scenario can call several REST services, drive a real browser and pass data between the two.

| | |
|---|---|
| Language | Java 17, Maven |
| Browser | [Playwright for Java](https://playwright.dev/java/) 1.48 |
| API | [REST Assured](https://rest-assured.io/) 5.5, API classes created by `ApiFactory` |
| BDD | Cucumber 7 (Gherkin feature files), PicoContainer for dependency injection |
| Runner | TestNG, with scenarios running in parallel and configurable retries |
| Config | `common.properties` for shared settings, plus one properties file per environment (dev, test, uat, ci) with `${VAR}` placeholders for URLs |
| Reports | Run summary, Cucumber, Allure and Extent |
| CI | GitHub Actions, one job per test suite |

## What the framework does

- **Shared and per-environment config.** `src/test/resources/common.properties` holds what all environments share (browser,
  headless, wait times). `dev`, `test`, `uat` and `ci` each have a small properties file with their URLs, including
  the base URL the pages and the API classes use (`Config.getBaseUrl()`). The default environment is
  `environment` in common.properties (dev); choose another with `-Denv=uat`.
  See [docs/running-tests.md](docs/running-tests.md).
- **Parallel or sequential, by tag.** `@Parallel` scenarios run on several threads (4 by default,
  `-Dthreads=N`); `@Sequential` ones run alone, one after the other. Each worker thread keeps one browser, and
  each scenario gets its own browser context and data store, so scenarios never share state.
- **A clean slate per run.** Reports, traces and logs of the previous run are deleted before a new run starts,
  and the run's console output is also written to `target/logs/run.log`.
- **Retries of failed scenarios.** Only the failed scenario runs again, up to `retry.count` times, and only if it
  matches the `retry.tags` expression. A list of scenarios that still failed lets you re-run exactly those.
- **API and UI work in one scenario.** API steps and GUI steps share data through the scenario's `TestSession`:
  an API step stores the customer it created as "the customer", and the GUI steps search for it and compare the
  page with it (and the other way round).
- **API classes as in the existing framework.** Each service has an API class with a no-argument constructor
  that reads its base URL with `Config.getBaseUrl()` and calls the service with REST Assured
  (`CustomerApi.postCustomer(customer)` returns the `Response`). `ApiFactory.getApi(CustomerApi.class)` creates
  each API class once and hands out the same instance. Request and response bodies are model classes
  (`apis/model/Customer`). See [docs/api.md](docs/api.md).
- **Locators in page objects.** Page objects write their locators in Java with Playwright's own methods, one
  method per element, on a self-healing page; no locator file. Every page waits until it has finished loading
  (`shared().waitUntilReady()`). See [docs/locators.md](docs/locators.md) and
  [docs/page-components.md](docs/page-components.md).
- **Self-healing locators.** When a selector stops matching (for example, an id is renamed), the framework
  finds the element from a stored fingerprint, keeps the test running and reports the heal so someone
  updates the page object. See [docs/healing.md](docs/healing.md).
- **Clear reporting.** You get a one-page HTML run summary, **Allure** and **Extent** reports, the full Cucumber
  reports, a failure screenshot, a Playwright trace and a video for every failed scenario, plus a GitHub job
  summary in CI.
  See [docs/reporting.md](docs/reporting.md).
- **Automatic cleanup.** Customers and other resources a scenario creates are deleted after it, whether it
  passed or failed.

The architecture and the flow of a test run are described in [docs/architecture.md](docs/architecture.md).

## Project layout

```
agentic-qa-java/
├── pom.xml                              dependencies, Surefire config, -Denv / -Dthreads defaults
├── healing/fingerprints.<env>.json      healing baseline per environment (kept in git)
├── docs/                                architecture, running, API classes, locators, healing, reporting
├── .github/
│   ├── workflows/tests.yml              CI: starts the sample app, runs the api and ui suites
│   └── scripts/job_summary.py           turns run-summary.json into a GitHub job summary
└── src/
    ├── main/java/com/agenticqa/
    │   ├── Config.java                  loads the properties, static getters
    │   ├── core/                        TestSession, BrowserPool, UniqueData
    │   ├── api/                         Api (marker interface), ApiFactory
    │   ├── pages/                       PageComponent, PageComponentFactory, Pages, Window
    │   │   ├── femodule/                HomePage, PricePage, UniquePage, LoginPage
    │   │   ├── sample/                  CustomersPage (the sample app)
    │   │   └── shared/                  CommonActions, GenericPage, SharedElements, WindowNavigator
    │   ├── ui/                          GridLibrary, GridActions, SortOrder, PageElements, LocatorRepository, BrowserWindow
    │   └── healing/                     HealingPage, HealingLocator, Healer, HealingScorer, Fingerprint(Store), HealEvent
    ├── main/resources/
    │   └── locators/                    grid.json: the data grid's locators (page objects keep theirs in Java)
    ├── test/java/com/agenticqa/
    │   ├── runner/                      TestRunner (Cucumber + TestNG, parallel), ScenarioRetry, ScenarioContext
    │   │   └── hooks/                   TestInitializeHooks (@Before / @After), DebugInformationCollector, TestDataSetup
    │   ├── apis/                        API classes (CustomerApi, WebserviceAdapterValidationApi), REST Assured
    │   │   └── model/                   request and response models (Customer)
    │   ├── steps/                       step definitions and cleanup
    │   ├── reporting/                   RunSummaryPlugin (run summary), ReportSetupPlugin (Allure/Extent)
    │   └── core/, api/, ui/, pages/,    unit tests (ApiFactory, TestSession, LocatorRepository,
    │       healing/                     Config, HealingScorer, grids, windows)
    └── test/resources/                  features/, allure.properties, extent.properties
                                         common.properties: shared (browser, waits, execution, cleanup, healing, retry)
                                         dev/test/uat/ci.properties: per environment (UI URL, service base URLs)
        └── features/{api,ui,e2e}/       Gherkin feature files
```

## Setup

### Prerequisites

- **JDK 17** or newer (`java -version`)
- **Maven 3.8+** (`mvn -v`)
- **The application under test.** The tests target the sample FastAPI app in the separate
  `sample-target-app` repository. It needs [uv](https://docs.astral.sh/uv/) (and Python, which uv can
  install for you).

### 1. Start the application under test

```bash
cd ../sample-target-app
uv sync
uv run uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Check that it is up: <http://127.0.0.1:8000/> shows the customers page, and
<http://127.0.0.1:8000/docs> shows the API.

### 2. Install the dependencies and the browser

```bash
mvn -q test-compile
mvn -q org.codehaus.mojo:exec-maven-plugin:3.5.0:java \
    -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install chromium"
```

On Linux, use `install --with-deps chromium` to also install the system libraries. API-only scenarios never
start a browser: the API classes call their services directly with REST Assured. If the browser is missing,
Playwright downloads it on first use.

### 3. Check the configuration (optional)

```bash
mvn -q test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=com.agenticqa.ConfigCheck -Denv=dev
```

This prints the active environment and the settings it will use, with placeholders and `-D` overrides applied.

## Running tests

| Goal | Command |
|---|---|
| Everything (scenarios and unit tests) | `mvn test` |
| One suite, by tag | `mvn test -Dcucumber.filter.tags="@api"` |
| Combined tags | `mvn test -Dcucumber.filter.tags="@ui and not @healing"` |
| Smoke tests | `mvn test -Dcucumber.filter.tags="@smoke"` |
| Another environment | `mvn test -Denv=test` or `-Denv=uat` (reads `src/test/resources/<name>.properties`) |
| More or fewer threads | `mvn test -Dthreads=8` (`-Dthreads=1` runs one scenario at a time) |
| Retry failed scenarios | `mvn test -Dretry.count=2 -Dretry.tags="@ui"` (default: the `retry` section of the env file) |
| Re-run what failed last time | `mvn test -Dcucumber.features=@target/reports/failed-scenarios.txt` |
| Allure HTML report | `mvn allure:report` after the run (`mvn allure:serve` opens it) |
| Point the run elsewhere | `mvn test -Dui.baseUrl=http://localhost:9000` |
| Unit tests only | `mvn test -Dtest='*Test'` |

The environment can also be set with the `ENV` environment variable. The default is `dev`, which shows the
browser window (`headless: false`). `test`, `uat` and `ci` run headless. Environments, threads and retries are
described in [docs/running-tests.md](docs/running-tests.md).

### Tags in use

| Tag | Meaning |
|---|---|
| `@api` | REST-only scenarios, no browser |
| `@ui` | Scenarios that open the browser (includes the e2e ones) |
| `@e2e` | API and UI together in one scenario |
| `@healing` | Scenarios that rename ids on purpose to show self-healing |
| `@smoke` | A small, fast subset |
| `@noretry` | Never retried, even when retries are on |
| `@Parallel` | Runs in parallel with the other parallel scenarios (the default for untagged scenarios) |
| `@Sequential` | Runs alone, after the parallel scenarios; wins over `@Parallel` |

### Where to look after a run

| File | What it shows |
|---|---|
| `target/reports/run-summary.html` | **Start here.** Totals, failures with screenshots, healed locators |
| `target/reports/extent/index.html` | Extent Spark report (one file, screenshots embedded) |
| `target/reports/allure/index.html` | Allure report, after `mvn allure:report` |
| `target/reports/cucumber.html` | Every step of every scenario, with attachments |
| `target/reports/failed-scenarios.txt` | Scenarios that still failed after retries, ready to re-run |
| `target/artifacts/videos/*.webm` | Video of each failed scenario (`ui.video`: failed, always or off) |
| `target/artifacts/traces/*.zip` | Playwright trace of each failed scenario. Open it with `npx playwright show-trace <zip>` or at <https://trace.playwright.dev> |
| `target/healing/heals.jsonl` | One line per healed locator |
| `target/logs/run.log` | Everything the run printed: SLF4J log lines (API calls with status, created customers, cleanup, uniques), browser launches, errors. Format and level: `src/test/resources/simplelogger.properties` |

## Writing tests

### 1. A scenario using existing steps

Most new tests need no Java. Add a `.feature` file under `src/test/resources/features/<area>/` and tag it.
API and GUI steps can be mixed; they share "the customer" through the scenario's `TestSession`:

```gherkin
@ui @e2e
Feature: Customer journey

  Scenario: A customer created through the API is shown on the page
    Given a customer named "Name A" exists
    When I search the customers page for that customer
    Then Verify results show only that customer with status "active"
```

### 2. A new API class

Write an API class in `src/test/java/com/agenticqa/apis/`, in the same style as `CustomerApi`:

```java
public class ItemApi implements Api {
    private final String baseUrl;
    private final String itemsPath;

    public ItemApi() {
        this.baseUrl = Config.getBaseUrl();
        this.itemsPath = "/items";
    }

    public Response postItem(Object itemToPost) {
        Response response = RestAssured.given()
                .header("Accept", "*/*")
                .contentType(ContentType.JSON)
                .body(itemToPost)
                .post(baseUrl + itemsPath);
        if (response.getStatusCode() != 201) {
            Assert.fail("Error posting Item. Status code: " + response.getStatusCode()
                    + " : " + response.getBody().asString());
        }
        return response;
    }
}
```

Steps get it with `ApiFactory.getApi(ItemApi.class)`. Request and response bodies are model classes in
`apis/model/`. See [docs/api.md](docs/api.md).

### 3. A new page

1. Create a page object in `src/main/java/com/agenticqa/pages/<module>/` (like `pages/femodule/`) that
   implements `PageComponent`, with one field
   per element, set in the constructor on a self-healing page (`this.page = HealingPage.of(page, healer, this)`):
   ```java
   this.searchInput = this.page.locator("#search-input");                       // heals
   this.rows = this.plainPage.locator("#customers-table tr.customer-row");      // never heals
   ```
   Use `plainPage` for elements that can legitimately be missing (result rows, empty states). End its
   `verifyDisplayed()` with `shared().waitUntilReady()`.
2. Steps call page object methods and never use selectors themselves. See [docs/locators.md](docs/locators.md).
3. Commit `healing/fingerprints.<env>.json` after the first green local run, because it is the baseline healing compares against. Pipeline runs never write it; see [docs/healing.md](docs/healing.md).

### 4. New step definitions

Put them in `src/test/java/com/agenticqa/steps/`. Take what you need through the constructor, and
PicoContainer creates one instance per scenario:

```java
public class ItemSteps {
    private final ServiceCleanup cleanup;

    public ItemSteps(ServiceCleanup cleanup) {
        this.cleanup = cleanup;
    }

    @When("I add an item")
    public void addItem() {
        Item item = ApiFactory.getApi(ItemApi.class).postItem(new Item(...)).as(Item.class);
        ScenarioContext.item.set(item);                                        // later GUI or API steps read it
        cleanup.add("item " + item.getId(), () -> ApiFactory.getApi(ItemApi.class).deleteItem(item.getId()));
    }
}
```

To share data between step classes, add a `public static final ThreadLocal` field to `ScenarioContext` (`item`
above) and a `remove()` line for it in `ScenarioContext.clearAll()`; see [docs/scenario-context.md](docs/scenario-context.md). Register
anything the scenario creates for cleanup.

### 5. A new environment

Copy `src/test/resources/test.properties` to `<name>.properties` in the same folder, change the URLs (or the variable names) and run
with `-Denv=<name>`.

## CI

[`.github/workflows/tests.yml`](.github/workflows/tests.yml) runs on every push to `main`, on pull requests
and on demand. For each suite in the matrix (`api`, `ui`) it:

1. checks out this repository and the sample app (repository variable `SAMPLE_APP_REPO`, plus secret
   `SAMPLE_APP_TOKEN` if that repository is private),
2. starts the app on port 8000 and waits for it,
3. installs Chromium (UI suite only, cached),
4. runs `mvn test -Denv=ci -Dcucumber.filter.tags="@<suite>"`,
5. builds the Allure report, writes a job summary (including scenarios that passed only after a retry), and
   uploads reports (run summary, Allure, Extent, Cucumber), heal logs, traces and the app log.

To add a suite, add its tag to `matrix.suite`.

## Documentation

| Document | Contents |
|---|---|
| [docs/architecture.md](docs/architecture.md) | Layers, components, the scenario lifecycle and the workflow from start to finish |
| [docs/running-tests.md](docs/running-tests.md) | common.properties and environment files, wait times, @Parallel / @Sequential, cleanup before a run, retries, re-running failed scenarios |
| [docs/api.md](docs/api.md) | API classes, ApiFactory, models, sharing data with GUI steps, cleanup |
| [docs/scenario-context.md](docs/scenario-context.md) | Sharing data between steps with `ScenarioContext`: its static `ThreadLocal` values, adding one, `clearAll()`, how it differs from `TestSession` |
| [docs/mq.md](docs/mq.md) | ActiveMQ steps and `MqUtil`: settings, browse vs read, send/read/check steps, selectors, `ScenarioContext.mqMessage` |
| [docs/multiple-grids.md](docs/multiple-grids.md) | Several grids on one page: `I use the grid with column "..."`, `I use the grid in "..."`, `grid("column")`, `gridIn("container")`, `root()`, how long a choice lasts, errors, limits |
| [docs/grid-checks.md](docs/grid-checks.md) | Grid header checks: columns shown and resized, header filters ((Select All), search, tree lists), sorting by number, date, time, text or natural order |
| [docs/windows.md](docs/windows.md) | Windows: `current`, `switchToWindow`, `open`, `switchTo`, `window`, `makeCurrent`, `GenericPage` |
| [docs/page-components.md](docs/page-components.md) | Page objects per scenario: `TestSession.pageComponent` line by line, why a `Supplier`, `type.cast`, `synchronized`, and where the pages end |
| [docs/waits.md](docs/waits.md) | Which wait when: `page.waitForLoadState()`, the default and each page's own `verifyDisplayed()`, `grid().waitUntilLoaded()`, with examples |
| [docs/shared-locators.md](docs/shared-locators.md) | Shared locators (`SharedElements`, `shared()`) and one AG Grid library (`GridLibrary`, `grid()`) for every page and window, compared with the legacy framework's per-page copies |
| [docs/locators.md](docs/locators.md) | Locators written in page objects, and the grid's locator file |
| [docs/healing.md](docs/healing.md) | How self-healing locators and fingerprints work: one baseline per environment, code suggestions, the healing report |
| [docs/reporting.md](docs/reporting.md) | Every report (run summary, Allure, Extent, Cucumber), attachment and CI artifact |
