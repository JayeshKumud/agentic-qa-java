package com.agenticqa.runner;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.apis.AllureReportLogFilter;
import com.agenticqa.apis.ExtentReportLogFilter;
import com.agenticqa.Config;
import com.agenticqa.Config.Mode;
import com.agenticqa.core.RunCleaner;
import com.agenticqa.core.RunLog;
import com.agenticqa.reporting.AllurePublisher;
import com.agenticqa.reporting.ArtifactoryPublisher;
import com.agenticqa.reporting.JsonReporter;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.cucumber.testng.AbstractTestNGCucumberTests;
import io.cucumber.testng.CucumberOptions;
import io.cucumber.testng.FeatureWrapper;
import io.cucumber.testng.PickleWrapper;
import io.restassured.RestAssured;
import io.restassured.config.HttpClientConfig;
import org.testng.annotations.AfterSuite;
import org.testng.annotations.BeforeSuite;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Runs every scenario as its own TestNG test: @Parallel side by side (-Dthreads, default 4), @Sequential alone
 * afterwards. Options and reports are described in README.md and docs/running-tests.md.
 */
@CucumberOptions(
        features = "src/test/resources/features",
        glue = {"com.agenticqa.steps", "com.agenticqa.runner.hooks"},
        plugin = {"pretty",
                "com.agenticqa.reporting.ReportSetupPlugin",
                "com.agenticqa.reporting.JsonReporter",
                "html:target/reports/cucumber.html",
                "json:target/reports/cucumber.json",
                "com.agenticqa.reporting.RunSummaryPlugin:target/reports/run-summary.html",
                "com.agenticqa.reporting.HealingReportPlugin:target/healing",
                "io.qameta.allure.cucumber7jvm.AllureCucumber7Jvm",
                "com.aventstack.extentreports.cucumber.adapter.ExtentCucumberAdapter:"},
        monochrome = true)
@Slf4j
public class TestRunner extends AbstractTestNGCucumberTests {
    private static final FeatureAwareManager featureAwareManager = new FeatureAwareManager();

    static {
        RestAssured.useRelaxedHTTPSValidation();
        RestAssured.config = RestAssured.config()
                .httpClient(HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", 90000)
                        .setParam("http.socket.timeout", 90000)
                        .setParam("http.connection-manager.timeout", 90000L) // a long, as HttpClient expects
                );
        RestAssured.filters(new ExtentReportLogFilter());
        RestAssured.filters(new AllureReportLogFilter());
        System.setProperty("com.amazonaws.sdk.disableCertChecking", "true");
        System.setProperty("aws.java.v1.disableDeprecationAnnouncement", "true");
    }

    /** All scenarios, or with -DfeatureAware=true only those the feature flags allow. */
    @Override
    @DataProvider(parallel = true)
    public Object[][] scenarios() {
        if (!Config.isFeatureAware()) {
            return super.scenarios();
        } else {
            try {
                featureAwareManager.initializeFeatureSet();
                Object[][] allScenarios = super.scenarios();
                List<Object[]> featureAwareTestSet = new ArrayList<>();
                for (Object[] scenario : allScenarios) {
                    PickleWrapper wrapper = (PickleWrapper) scenario[0];
                    if (featureAwareManager.shouldRunTest(wrapper.getPickle())) {
                        featureAwareTestSet.add(scenario);
                    }
                }
                return featureAwareTestSet.toArray(new Object[0][0]);
            } catch (RuntimeException ex) {
                // Thrown here, the run would silently pass with one skipped test, so we exit and fail the build instead.
                log.error("Some error encountered while retrieving feature flags: {}", ex.getMessage());
                System.exit(1);
                return null;
            }
        }
    }

    /** Empties the previous run's reports and logs and starts the run log, before Cucumber opens any report file. */
    @BeforeSuite(alwaysRun = true)
    public void beforeSuite() {
        log.info("Clearing Existing Allure Reports and Extent Reports");
        RunCleaner.clean(); // target/allure-results, target/reports (keeps the rerun file), ...
        RunLog.start(Config.getLogFile());
    }

    @AfterSuite(alwaysRun = true)
    public void afterSuite() {
        ObjectNode testExecutionSummary = JsonReporter.testExecutionSummaryJO;
        try {
            if (Config.isRunningInPipeline()) {
                ArtifactoryPublisher.publishArtifactoryReports();
                AllurePublisher.publishAllureReports();
                testExecutionSummary.put("jfrog_report_url", ArtifactoryPublisher.JFROG_ARTIFACTORY_REPORT_URL);
                testExecutionSummary.put("allure_report_url", AllurePublisher.ALLURE_REPORT_URL);
                log.info("JFROG ARTIFACTORY REPORT URL : {}", ArtifactoryPublisher.JFROG_ARTIFACTORY_REPORT_URL);
                log.info("ALLURE REPORT URL : {}", AllurePublisher.ALLURE_REPORT_URL);
            }
        } catch (Exception e) {
            log.error("Error during report publishing", e);
        } finally {
            System.out.println(testExecutionSummary);
            RunLog.stop();
        }
    }

    /** The scenarios that run in parallel: tagged @Parallel, or untagged when the default mode is parallel. */
    @DataProvider(parallel = true)
    public Object[][] parallelScenarios() {
        return select(Mode.PARALLEL);
    }

    /** The scenarios that run one at a time: tagged @Sequential, or untagged when the default mode is sequential. */
    @DataProvider(parallel = false)
    public Object[][] sequentialScenarios() {
        return select(Mode.SEQUENTIAL);
    }

    /** Runs one parallel scenario; a failed one may run again ({@link ScenarioRetry}). */
    @Test(groups = "cucumber", description = "Runs parallel Cucumber scenarios", dataProvider = "parallelScenarios",
            retryAnalyzer = ScenarioRetry.class, priority = 0)
    public void runParallelScenario(PickleWrapper pickleWrapper, FeatureWrapper featureWrapper) {
        super.runScenario(pickleWrapper, featureWrapper);
    }

    /** Runs one sequential scenario, after all parallel ones, with nothing else running. */
    @Test(groups = "cucumber", description = "Runs sequential Cucumber scenarios",
            dataProvider = "sequentialScenarios", retryAnalyzer = ScenarioRetry.class, priority = 1)
    public void runSequentialScenario(PickleWrapper pickleWrapper, FeatureWrapper featureWrapper) {
        super.runScenario(pickleWrapper, featureWrapper);
    }

    /** Disabled: replaced by the two methods above. */
    @Override
    @Test(enabled = false)
    public void runScenario(PickleWrapper pickleWrapper, FeatureWrapper featureWrapper) {
        super.runScenario(pickleWrapper, featureWrapper);
    }

    private Object[][] select(Mode mode) {
        Object[][] rows = Arrays.stream(scenarios()) // feature-aware, see scenarios()
                .filter(row -> Config.modeOf(((PickleWrapper) row[0]).getPickle().getTags()) == mode)
                .toArray(Object[][]::new);
        System.out.printf("[EXECUTION] %d scenario(s) run %s%n", rows.length,
                mode == Mode.PARALLEL ? "in parallel" : "sequentially");
        return rows;
    }
}
