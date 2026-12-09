package com.agenticqa.reporting;

import com.agenticqa.reporting.HealingReportPlugin.Baseline;
import com.agenticqa.reporting.HealingReportPlugin.Report;
import com.agenticqa.reporting.HealingReportPlugin.ScenarioHeal;
import com.agenticqa.ui.healing.HealEvent;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/** The healing report: locators to update with their code, expected heals apart, and the baseline's changes. */
public class HealingReportPluginTest {

    private static HealEvent heal(String key, String suggestion) {
        return new HealEvent(key, "search input", "CustomersPage.java:42", "#search-input", "#customer-search", 0.8,
                0.3, "http://app/customers", "2026-12-09T10:00:00Z", suggestion);
    }

    @Test
    public void writesTheLocatorsToUpdateWithTheirCode() throws IOException {
        String code = "page.getByPlaceholder(\"Search by name\", new Page.GetByPlaceholderOptions().setExact(true))";
        List<ScenarioHeal> heals = List.of(
                new ScenarioHeal(heal("CustomersPage > #search-input", code), "Search", "features/a.feature:3", "passed", false),
                new ScenarioHeal(heal("CustomersPage > #search-input", code), "Search again", "features/a.feature:9", "failed", false),
                new ScenarioHeal(heal("CustomersPage > #add", null), "Heal on purpose", "features/h.feature:5", "passed", true));
        Baseline baseline = new Baseline("healing/fingerprints.ci.json", "target/healing/fingerprints.ci.updated.json",
                false, List.of("CustomersPage > #new"), List.of(), Map.of());
        Report report = Report.of(heals, baseline, Instant.now(), Duration.ofSeconds(3));

        assertEquals(report.totals().heals(), 3);
        assertEquals(report.totals().unexpected(), 2);
        assertEquals(report.totals().locatorsToFix(), 1);
        assertEquals(report.fixes().get(0).heals(), 2);
        assertEquals(report.fixes().get(0).scenarios(), List.of("Search", "Search again"));

        Path dir = Files.createTempDirectory(Paths.get("target"), "healing-report-");
        HealingReportPlugin.write(dir, report);
        String html = Files.readString(dir.resolve("healing-report.html"));
        assertTrue(html.contains("Locators to update"), html);
        assertTrue(html.contains("page.getByPlaceholder(&quot;Search by name&quot;"), html);
        assertTrue(html.contains("Expected heals (@healing scenarios)"), html);
        assertTrue(html.contains("not written: healing.updateBaseline=false"), html);
        assertTrue(Files.readString(dir.resolve("healing-report.json")).contains("\"locatorsToFix\" : 1"));
    }
}
