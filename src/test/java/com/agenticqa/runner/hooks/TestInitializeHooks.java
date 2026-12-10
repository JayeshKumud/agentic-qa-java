package com.agenticqa.runner.hooks;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.api.ApiFactory;
import com.agenticqa.apis.EnergyProfileCalculatorApi;
import com.agenticqa.apis.UnitManagerApi;
import com.agenticqa.runner.ScenarioContext;
import com.agenticqa.core.TestSession;
import com.agenticqa.reporting.HealingReportPlugin;
import com.agenticqa.reporting.TestExecutionResult;
import com.agenticqa.pages.PageComponentFactory;
import com.agenticqa.pages.Screenshot;
import com.agenticqa.pages.shared.WindowNavigator;
import com.agenticqa.healing.ElementLookup;
import com.agenticqa.healing.HealEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.aventstack.extentreports.cucumber.adapter.ExtentCucumberAdapter;
import io.cucumber.java.After;
import io.cucumber.java.AfterStep;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import io.qameta.allure.Allure;
import org.testng.SkipException;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Before/after hooks of every scenario and step. @Before runs lowest order first (1 bindSession, 2 checkTags,
 * 3 setUpBaseData); @After runs highest first (7 evidence, 6 debug info, 5 video, 4 closeBrowser, 1 teardownData,
 * 0 clearScenarioContext).
 */
@Slf4j
public class TestInitializeHooks {
    private static final ObjectMapper HEALS_JSON =
            new ObjectMapper();

    /** Result of every scenario of the run, by test id; written by {@code JsonReporter}. Scenarios run in parallel. */
    public static final Map<String, TestExecutionResult> testExecutionMap =
            Collections.synchronizedMap(new LinkedHashMap<>());

    private final TestSession session;
    private long featureStartTime;
    /** How many element lookups a failed step logs, newest first. */
    private static final int LOOKUPS_LOGGED = 5;
    /** True once the failed step's element lookups were logged; later steps are skipped, not failed. */
    private boolean lookupsLogged;

    /** Pico injects these; windows is asked for so it exists (and registers) from the first hook on. */
    public TestInitializeHooks(TestSession session, WindowNavigator windows) {
        this.session = session;
    }

    /** Binds the session to this thread so {@code TestSession.current()} works, and starts the clock. Runs first. */
    @Before(order = 1)
    public void bindSession(Scenario scenario) {
        featureStartTime = System.currentTimeMillis();
        session.scenarioName(scenario.getName());
        session.bindToCurrentThread();
    }

    /** Skips a {@code @MUTED} scenario and fails one without a valid {@code @PRGBATR-} tag. */
    @Before(order = 2)
    public void checkTags(Scenario scenario) {
        List<String> tags = new ArrayList<>(scenario.getSourceTagNames());
        log.info("Tags found - {} ", tags);
        // RetryContext.setTags(tags) is not needed: ScenarioRetry reads the scenario's tags itself
        boolean isMuted = tags.stream().map(String::toUpperCase).anyMatch(t -> t.contains("@MUTED"));
        if (isMuted) {
            log.info("This test is muted. Hence, skipping this test....");
            throw new SkipException("Skipping this test");
        }
        if (tags.isEmpty()) {
            log.error("No tags found...");
            throw new AssertionError("No tags found. Expected a tag starting with @PRGBATR- followed by 4-6 digits.");
        }
        String jiraTCTag = null;
        for (String t : tags) {
            if (t != null && t.startsWith("@PRGBATR-")) {
                jiraTCTag = t.trim();
                break;
            }
        }
        if (jiraTCTag == null) {
            log.error("Missing required @PRGBATR- tag. Tags found - {} ", tags);
            throw new AssertionError("Missing required @PRGBATR- jira test case tag.");
        }
        Pattern pattern = Pattern.compile("^@PRGBATR-\\d{4,6}$", Pattern.CASE_INSENSITIVE);
        if (!pattern.matcher(jiraTCTag).matches()) {
            log.error("Invalid tag format. The first tag that starts with @PRGBATR- must be exactly @PRGBATR- followed by 4-6 digits. Found: " + jiraTCTag);
            throw new AssertionError(
                    "Invalid tag format. The first tag that starts with @PRGBATR- must be exactly @PRGBATR- followed by 4-6 digits. Found: " + jiraTCTag
            );
        }
    }


    /** Prepares the base test data ({@link TestDataSetup}, placeholder). */
    @Before(order = 3)
    public void setUpBaseData() {
        TestDataSetup testDataSetup = new TestDataSetup();
        // testDataSetup.tieBreak();
    }

    /** Logs the failed step's element lookups and attaches a screenshot of the current window. */
    @AfterStep
    public void afterStep(Scenario scenario) {
        logElementLookupsOfFailedStep(scenario);
        if (session.hasPage()) {
            try {
                String screenshotName = scenario.getName().replaceAll(" ", "");
                byte[] screenshot = PageComponentFactory.takeScreenshot(false);   // the visible part, after every step

                scenario.attach(screenshot, "image/png", screenshotName);
                Screenshot.takeScreenshot();   // full page, to Allure
            } catch (Exception e) {
                log.error("Failed to take screenshot: {}", e.getMessage());
            }
        }
    }

    /**
     * When a step fails, logs its last element lookups (newest first) to the reports and console, so a bare
     * timeout shows which element it waited for.
     */
    private void logElementLookupsOfFailedStep(Scenario scenario) {
        if (lookupsLogged || !scenario.isFailed()) return;
        lookupsLogged = true;
        List<ElementLookup> lookups = new ArrayList<>(session.elementLookups());
        if (lookups.isEmpty()) return;
        Collections.reverse(lookups);
        String text = "Elements looked up last before the failure (newest first; the failed element is usually the first):"
                + System.lineSeparator()
                + lookups.stream().limit(LOOKUPS_LOGGED).map(ElementLookup::describe)
                        .collect(Collectors.joining(System.lineSeparator()));
        log.error(text);
        scenario.attach(text, "text/plain", "element lookups"); // cucumber.html and Allure
        if (ExtentCucumberAdapter.getCurrentStep() != null) {
            ExtentCucumberAdapter.addTestStepLog("<pre>" + text.replace("&", "&amp;").replace("<", "&lt;")
                    .replace(">", "&gt;") + "</pre>");
        }
    }

    /** Attaches the healed locators, and a full-page screenshot if the scenario failed. */
    @After(order = 7)
    public void attachHealsAndFailureScreenshot(Scenario scenario) {
        List<HealEvent> heals = session.healEvents();
        if (!heals.isEmpty()) {
            String text = heals.stream().map(HealEvent::summary).collect(Collectors.joining(System.lineSeparator()));
            scenario.attach("Locators healed - update the page object line or locator file named in each:"
                    + System.lineSeparator() + text, "text/plain", "self-healing");
            try {
                // read by HealingReportPlugin for the healing report (target/healing/healing-report.html)
                scenario.attach(HEALS_JSON.writeValueAsString(heals), "application/json", HealingReportPlugin.ATTACHMENT);
            } catch (JsonProcessingException e) {
                log.warn("Cannot attach the heals as JSON: {}", e.getMessage());
            }
        }
        if (scenario.isFailed() && session.hasPage()) {
            try {
                byte[] png = PageComponentFactory.takeScreenshot();   // the whole page
                scenario.attach(png, "image/png", "failure-screenshot");
            } catch (RuntimeException ignored) {
                // a missing screenshot must not hide the real failure
            }
        }
    }

    @After(order = 6)
    public void collectDebugInformation(Scenario scenario) {
        if (scenario.isFailed()) {
            new DebugInformationCollector().collect();
        }
    }

    @After(order = 5)
    public void saveVideo(Scenario scenario) {
        if (scenario.isFailed() && session.hasPage()) {
            // the video is complete only after the browser context is closed, so close it here;
            // closeBrowser (order 4) then finds nothing left to close
            closeBrowser(scenario);
        }
    }

    /**
     * Closes the scenario's browser context (the browser stays for the next scenario). Keeps the trace and video
     * of a failed scenario; a second call does nothing.
     */
    @After(order = 4)
    public void closeBrowser(Scenario scenario) {
        TestSession.SavedFiles saved = session.close(scenario.isFailed());
        String name = scenario.getName().replaceAll(" ", "");
        if (saved.trace() != null) {
            scenario.attach(saved.trace().toAbsolutePath().toString(), "text/plain", "trace");
            attachToAllure(name, "application/zip", saved.trace(), "zip");
        }
        if (saved.video() != null) {
            scenario.attach(saved.video().toAbsolutePath().toString(), "text/plain", "video");
            attachToAllure(name, "video/webm", saved.video(), "webm");
        }
    }

    @After(order = 1)
    public void teardownData(Scenario scenario) {
        log.info("Clearing after scenario data");
        UnitManagerApi unitManagerApi = ApiFactory.getApi(UnitManagerApi.class);
        EnergyProfileCalculatorApi epcApi = ApiFactory.getApi(EnergyProfileCalculatorApi.class);

        boolean isTelephoneInstructionsScenario =
                scenario.getSourceTagNames().contains("@TelephoneInstructions");
        if (ScenarioContext.zoneId.get() != null && !isTelephoneInstructionsScenario) {
            try {
                long zoneId = ScenarioContext.zoneId.get();
                unitManagerApi.deleteZone(zoneId, true);
                log.info("{} zone deleted successfully", zoneId);
                try {
                    epcApi.deleteZoneSummaries(Set.of(zoneId));
                } catch (AssertionError e) {
                    log.info("Epc delete zone summary endpoint was not available: {}", e.getMessage());
                }
            } catch (Exception | AssertionError e) {
                log.info("No zones found to delete");
            }
        }
        long testEndTime = System.currentTimeMillis();
        float duration = (float) ((testEndTime - featureStartTime) / 1000.0);
        testResultUpdated(scenario, duration);
    }

    /** Empties every {@link ScenarioContext} value, so the next scenario on this pooled thread starts empty. Runs last. */
    @After(order = 0)
    public void clearScenarioContext() {
        ScenarioContext.clearAll();
    }

    public void testResultUpdated(Scenario scenario, float duration) {
        LinkedHashMap<String, Object> testResult = new LinkedHashMap<String, Object>();
        String testId = "";
        testId = scenario.getName();
        testResult.put("testCaseResult", scenario.getStatus());
        testResult.put("testCaseName", scenario.getName());
        if (!testId.isEmpty()) {
            testResult.put("testCaseId", testId);
        } else {
            testResult.put("testCaseId", "");
        }
        TestExecutionResult testExecutionResult = new TestExecutionResult();
        testExecutionResult.setTestId(testId);
        testExecutionResult.setDuration(duration);
        if (scenario.isFailed()) {
            testExecutionResult.setStatus("Failed");
        } else {
            testExecutionResult.setStatus("Passed");
        }
        testExecutionMap.put(testId, testExecutionResult);
        log.info("Test Result is {}", testResult);
    }

    private static void attachToAllure(String name, String type, Path file, String extension) {
        try {
            Allure.addAttachment(name, type, new ByteArrayInputStream(Files.readAllBytes(file)), extension);
        } catch (Exception ex) {
            log.error("Exception encountered when attaching {}: {}", file, ex.getMessage());
        }
    }
}
