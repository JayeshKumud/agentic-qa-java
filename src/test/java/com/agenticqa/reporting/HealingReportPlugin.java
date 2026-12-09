package com.agenticqa.reporting;

import com.agenticqa.config.Settings;
import com.agenticqa.ui.healing.Fingerprint;
import com.agenticqa.ui.healing.FingerprintStore;
import com.agenticqa.ui.healing.HealEvent;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.EmbedEvent;
import io.cucumber.plugin.event.EventPublisher;
import io.cucumber.plugin.event.TestCase;
import io.cucumber.plugin.event.TestCaseFinished;
import io.cucumber.plugin.event.TestRunFinished;
import io.cucumber.plugin.event.TestRunStarted;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Cucumber plugin that writes the self-healing report: target/healing/healing-report.html and .json. It lists the
 * locators to update (with the Playwright code to put in the page object), the heals the {@value #EXPECTED_TAG}
 * scenarios cause on purpose, every heal, and the fingerprints this run added to or changed in the baseline, and
 * prints {@code [HEAL]} lines. Register it in {@code @CucumberOptions(plugin =
 * "com.agenticqa.reporting.HealingReportPlugin:target/healing")}.
 * <p>
 * The heals come from the scenarios' {@value #ATTACHMENT} attachment (TestInitializeHooks). A retried scenario
 * counts with its last attempt only.
 */
public class HealingReportPlugin implements ConcurrentEventListener {

    /** The attachment the hooks write the scenario's heals to, as a JSON list of HealEvent. */
    public static final String ATTACHMENT = "self-healing.json";
    /** The tag of scenarios that heal on purpose. */
    static final String EXPECTED_TAG = "@healing";

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private final Path dir;
    private final Map<UUID, List<HealEvent>> healsByCase = new ConcurrentHashMap<>();
    /** The last attempt of each scenario, by feature file and line. */
    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();
    private volatile Instant started = Instant.now();

    /**
     * Called by Cucumber with the text after the colon in the plugin option.
     *
     * @param dir the report folder
     */
    public HealingReportPlugin(String dir) {
        this.dir = Paths.get(dir.isBlank() ? Settings.getHealingReportDir() : dir);
    }

    @Override
    public void setEventPublisher(EventPublisher publisher) {
        publisher.registerHandlerFor(TestRunStarted.class, e -> started = e.getInstant());
        publisher.registerHandlerFor(EmbedEvent.class, this::onEmbed);
        publisher.registerHandlerFor(TestCaseFinished.class, this::onFinished);
        publisher.registerHandlerFor(TestRunFinished.class, this::onRunFinished);
    }

    private void onEmbed(EmbedEvent event) {
        if (!ATTACHMENT.equals(event.getName())) return;
        try {
            List<HealEvent> heals = MAPPER.readValue(event.getData(), new TypeReference<List<HealEvent>>() {});
            healsByCase.put(event.getTestCase().getId(), heals);
        } catch (IOException e) {
            System.out.println("[HEAL] cannot read the heals of " + event.getTestCase().getName() + ": " + e.getMessage());
        }
    }

    private void onFinished(TestCaseFinished event) {
        TestCase testCase = event.getTestCase();
        String location = location(testCase);
        List<HealEvent> heals = healsByCase.getOrDefault(testCase.getId(), List.of());
        attempts.put(location, new Attempt(testCase.getName(), location,
                event.getResult().getStatus().name().toLowerCase(), testCase.getTags().contains(EXPECTED_TAG), heals,
                event.getInstant()));
    }

    private void onRunFinished(TestRunFinished event) {
        List<ScenarioHeal> all = new ArrayList<>();
        for (Attempt attempt : attempts.values()) {
            for (HealEvent heal : attempt.heals()) {
                all.add(new ScenarioHeal(heal, attempt.scenario(), attempt.location(), attempt.status(),
                        attempt.expected()));
            }
        }
        Baseline baseline = Baseline.of(FingerprintStore.shared());
        Report report = Report.of(all, baseline, started, Duration.between(started, event.getInstant()));
        write(dir, report);
        if (!all.isEmpty()) {
            System.out.printf("[HEAL] %d locator heal(s) in %d scenario(s)%s. Report: %s%n", report.totals().heals(),
                    report.totals().scenarios(), report.totals().expected() > 0
                            ? " (" + report.totals().expected() + " expected, in " + EXPECTED_TAG + " scenarios)" : "",
                    dir.resolve("healing-report.html").toAbsolutePath());
            for (Fix fix : report.fixes()) {
                if (!fix.expected()) {
                    System.out.printf("[HEAL]   update %s: \"%s\" '%s' -> %s (score %.2f)%n", fix.file(),
                            fix.description(), fix.oldSelector(), fix.fix(), fix.score());
                }
            }
        }
        if (!baseline.added().isEmpty() || !baseline.updated().isEmpty()) {
            System.out.printf("[HEAL] baseline: %d new, %d changed fingerprint(s) %s%n", baseline.added().size(),
                    baseline.updated().size(), baseline.written()
                            ? "written to " + baseline.file()
                            : "in " + baseline.writtenTo() + " (not written to " + baseline.file()
                            + ": healing.updateBaseline=false, as in a pipeline)");
        }
    }

    /**
     * Writes healing-report.json and healing-report.html.
     *
     * @param dir    the report folder
     * @param report the report
     */
    static void write(Path dir, Report report) {
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("healing-report.json"), MAPPER.writeValueAsString(report),
                    StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("healing-report.html"), html(report), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write the healing report in " + dir, e);
        }
    }

    private static String location(TestCase testCase) {
        String uri = testCase.getUri().toString();
        int features = uri.indexOf("features/");
        return (features >= 0 ? uri.substring(features) : uri) + ":" + testCase.getLocation().getLine();
    }

    // ------------------------------------------------------------------ data

    /** One attempt of a scenario. */
    private record Attempt(String scenario, String location, String status, boolean expected, List<HealEvent> heals,
                           Instant finished) {}

    /** A heal with the scenario it happened in. */
    record ScenarioHeal(HealEvent heal, String scenario, String location, String status, boolean expected) {}

    /** One locator to update: the heals of one element to one selector. */
    record Fix(String file, String key, String description, String oldSelector, String newSelector, String suggestion,
               double score, double runnerUp, int heals, List<String> scenarios, boolean expected) {

        /** @return what to write instead of the old locator: the suggested code, else the new selector */
        String fix() {
            return suggestion != null ? suggestion : newSelector;
        }
    }

    /** What the run did to the baseline. */
    record Baseline(String file, String writtenTo, boolean written, List<String> added, List<String> updated,
                    Map<String, Fingerprint> fingerprints) {

        static Baseline of(FingerprintStore store) {
            if (store == null) return new Baseline(Settings.getFingerprintsFile(), null, false, List.of(), List.of(), Map.of());
            Map<String, Fingerprint> changed = new LinkedHashMap<>();
            Set<String> keys = new LinkedHashSet<>(store.added());
            keys.addAll(store.updated());
            for (String key : keys) changed.put(key, store.get(key));
            boolean changes = !keys.isEmpty();
            return new Baseline(store.file().toString(), store.writtenTo().toString(),
                    changes && store.file().equals(store.writtenTo()), List.copyOf(store.added()),
                    List.copyOf(store.updated()), changed);
        }
    }

    /** Counts for the cards at the top. */
    record Totals(int heals, int unexpected, int expected, int scenarios, int locatorsToFix, int baselineAdded,
                  int baselineUpdated) {}

    /** Everything the report shows. */
    record Report(String startTime, long durationMs, Map<String, Object> settings, Totals totals, List<Fix> fixes,
                  List<ScenarioHeal> heals, Baseline baseline) {

        static Report of(List<ScenarioHeal> all, Baseline baseline, Instant started, Duration duration) {
            List<ScenarioHeal> sorted = new ArrayList<>(all);
            sorted.sort(Comparator.comparing(h -> h.heal().at()));
            List<Fix> fixes = fixes(sorted);
            Map<String, Object> settings = new LinkedHashMap<>();
            settings.put("enabled", Settings.isHealingEnabled());
            settings.put("minScore", Settings.getMinScore());
            settings.put("probeTimeoutMs", Settings.getProbeTimeoutMs());
            settings.put("environment", Settings.getEnvironment());
            Totals totals = new Totals(sorted.size(), (int) sorted.stream().filter(h -> !h.expected()).count(),
                    (int) sorted.stream().filter(ScenarioHeal::expected).count(),
                    (int) sorted.stream().map(ScenarioHeal::location).distinct().count(),
                    (int) fixes.stream().filter(f -> !f.expected()).count(), baseline.added().size(),
                    baseline.updated().size());
            return new Report(STAMP.format(started), duration.toMillis(), settings, totals, fixes, sorted, baseline);
        }

        /** Groups heals by element and new selector; the ones to update first. */
        private static List<Fix> fixes(List<ScenarioHeal> all) {
            Map<String, List<ScenarioHeal>> byElement = new LinkedHashMap<>();
            for (ScenarioHeal h : all) {
                byElement.computeIfAbsent(h.heal().key() + " " + h.heal().newSelector(), k -> new ArrayList<>()).add(h);
            }
            List<Fix> fixes = new ArrayList<>();
            for (List<ScenarioHeal> heals : byElement.values()) {
                HealEvent first = heals.get(0).heal();
                fixes.add(new Fix(first.file(), first.key(), first.description(), first.oldSelector(),
                        first.newSelector(), first.suggestion(),
                        heals.stream().mapToDouble(h -> h.heal().score()).min().orElse(0),
                        heals.stream().mapToDouble(h -> h.heal().runnerUp()).max().orElse(0), heals.size(),
                        heals.stream().map(ScenarioHeal::scenario).distinct().toList(),
                        heals.stream().allMatch(ScenarioHeal::expected)));
            }
            fixes.sort(Comparator.comparing(Fix::expected).thenComparing(Fix::file).thenComparing(Fix::key));
            return fixes;
        }
    }

    // ------------------------------------------------------------------ page

    static String html(Report report) {
        Totals totals = report.totals();
        double minScore = ((Number) report.settings().get("minScore")).doubleValue();
        List<Fix> toFix = report.fixes().stream().filter(f -> !f.expected()).toList();
        List<Fix> expected = report.fixes().stream().filter(Fix::expected).toList();
        Baseline baseline = report.baseline();

        StringBuilder out = new StringBuilder();
        out.append("""
                <!doctype html>
                <html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
                <title>Self-healing report</title>
                <style>
                  body { font: 14px/1.45 system-ui, sans-serif; margin: 24px; color: #1f2328; max-width: 1400px; }
                  h1 { font-size: 20px; margin: 0 0 4px; } h2 { font-size: 16px; margin: 28px 0 8px; } h3 { font-size: 14px; }
                  .muted { color: #656d76; font-size: 12px; }
                  .cards { display: flex; gap: 12px; margin: 16px 0; flex-wrap: wrap; }
                  .card { border: 1px solid #d0d7de; border-radius: 8px; padding: 10px 16px; min-width: 130px; }
                  .card b { display: block; font-size: 24px; } .card.warn b { color: #9a6700; } .card.ok b { color: #1a7f37; }
                  table { border-collapse: collapse; width: 100%; } th, td { text-align: left; vertical-align: top; padding: 6px 8px; border-bottom: 1px solid #d0d7de; }
                  th { font-weight: 600; font-size: 12px; color: #656d76; } .num { white-space: nowrap; text-align: right; }
                  code { font: 12px ui-monospace, SFMono-Regular, Consolas, monospace; background: #f6f8fa; padding: 1px 4px; border-radius: 4px; word-break: break-all; }
                  code.old { text-decoration: line-through; color: #cf222e; background: #fff8f8; } code.new { color: #1a7f37; background: #f0fff4; }
                  .score { display: inline-flex; align-items: center; gap: 6px; white-space: nowrap; }
                  .bar { position: relative; display: inline-block; width: 90px; height: 8px; background: #eaeef2; border-radius: 4px; }
                  .fill { position: absolute; left: 0; top: 0; bottom: 0; background: #1a7f37; border-radius: 4px; }
                  .ru, .min { position: absolute; top: -3px; bottom: -3px; width: 2px; } .ru { background: #9a6700; } .min { background: #1f2328; opacity: .5; }
                  .snippet { margin: 8px 0; } pre { background: #f6f8fa; border: 1px solid #d0d7de; padding: 8px; margin: 4px 0; font-size: 12px; white-space: pre-wrap; }
                  pre.fp { margin: 0; border: 0; padding: 0; background: none; }
                  tr.expected td { color: #656d76; } .st.failed { color: #cf222e; } .st.passed { color: #1a7f37; } .url { font-size: 12px; word-break: break-all; }
                  .empty { border: 1px dashed #d0d7de; border-radius: 8px; padding: 16px; color: #656d76; }
                  .legend { font-size: 12px; color: #656d76; margin: 4px 0 8px; } .legend i { display: inline-block; width: 10px; height: 8px; margin: 0 4px 0 10px; vertical-align: middle; }
                </style></head><body>
                <h1>Self-healing report</h1>
                """);
        out.append("<div class=\"muted\">").append(esc(report.startTime())).append(" · ")
                .append(format(report.durationMs())).append(" · environment ")
                .append(esc(String.valueOf(report.settings().get("environment")))).append(" · healing ")
                .append(Boolean.TRUE.equals(report.settings().get("enabled")) ? "on" : "off")
                .append(", minimum score ").append(report.settings().get("minScore"))
                .append(", probe ").append(report.settings().get("probeTimeoutMs")).append(" ms</div>\n");
        out.append("<div class=\"cards\">\n")
                .append(card(totals.unexpected(), "unexpected heals", true))
                .append(card(totals.locatorsToFix(), "locators to update", true))
                .append(card(totals.expected(), "expected heals (" + EXPECTED_TAG + ")", false))
                .append(card(totals.scenarios(), "scenarios with heals", false))
                .append("  <div class=\"card\"><b>").append(totals.baselineAdded()).append(" / ")
                .append(totals.baselineUpdated()).append("</b>fingerprints new / changed</div>\n</div>\n");

        out.append("<h2>Locators to update</h2>\n");
        if (toFix.isEmpty()) {
            out.append("<div class=\"empty\">Nothing to update: no locator healed outside the self-healing scenarios.</div>\n");
        } else {
            out.append("<p class=\"muted\">These locators found nothing, and the test went on with the element shown on"
                    + " the right. Put the new locator in the page object (or the locator file); the next passing local"
                    + " run then refreshes the baseline. Check that it is the element you mean: a heal is a best guess.</p>\n")
                    .append("<div class=\"legend\"><i style=\"background:#1a7f37\"></i>score of the element used"
                            + " <i style=\"background:#9a6700;width:2px\"></i>runner-up"
                            + " <i style=\"background:#1f2328;opacity:.5;width:2px\"></i>minimum score</div>\n")
                    .append(fixTable(toFix, minScore));
            for (String file : toFix.stream().map(Fix::file).distinct().toList()) {
                String lines = toFix.stream().filter(f -> f.file().equals(file))
                        .map(f -> f.suggestion() != null ? f.suggestion()
                                : "  \"" + f.key().substring(f.key().indexOf('.') + 1) + "\": { \"selector\": \""
                                        + f.newSelector().replace("\"", "\\\"") + "\", ... },")
                        .collect(Collectors.joining("\n"));
                out.append("<div class=\"snippet\"><div class=\"muted\">").append(esc(file)).append("</div><pre>")
                        .append(esc(lines)).append("</pre></div>\n");
            }
        }
        if (!expected.isEmpty()) {
            out.append("<h2>Expected heals (").append(EXPECTED_TAG).append(" scenarios)</h2>\n")
                    .append("<p class=\"muted\">Heals the self-healing scenarios cause on purpose; nothing to fix.</p>\n")
                    .append(fixTable(expected, minScore));
        }

        out.append("<h2>Every heal</h2>\n");
        if (report.heals().isEmpty()) {
            out.append("<div class=\"empty\">No locator was healed in this run.</div>\n");
        } else {
            out.append("<table><thead><tr><th class=\"num\">Time</th><th>Scenario</th><th>Element</th><th>Selector</th>"
                    + "<th>Score vs runner-up</th><th>Page</th></tr></thead><tbody>\n");
            for (ScenarioHeal h : report.heals()) {
                HealEvent e = h.heal();
                out.append("<tr class=\"").append(h.expected() ? "expected" : "").append("\">")
                        .append("<td class=\"num\">").append(esc(time(e.at()))).append("</td>")
                        .append("<td>").append(esc(h.scenario())).append("<div class=\"muted\">").append(esc(h.location()))
                        .append(" · <span class=\"st ").append(esc(h.status())).append("\">").append(esc(h.status()))
                        .append("</span>").append(h.expected() ? " · expected" : "").append("</div></td>")
                        .append("<td><b>").append(esc(e.description())).append("</b><div class=\"muted\">")
                        .append(esc(e.key())).append("</div></td>")
                        .append("<td><code class=\"old\">").append(esc(e.oldSelector())).append("</code> → <code class=\"new\">")
                        .append(esc(e.fix())).append("</code></td>")
                        .append("<td>").append(scoreBar(e.score(), e.runnerUp(), minScore)).append("</td>")
                        .append("<td class=\"url\">").append(esc(e.url())).append("</td></tr>\n");
            }
            out.append("</tbody></table>\n");
        }

        boolean changed = !baseline.added().isEmpty() || !baseline.updated().isEmpty();
        out.append("<h2>Baseline</h2>\n<p class=\"muted\">").append(esc(baseline.file())).append(' ')
                .append(baseline.written() ? "(written by this run)"
                        : changed ? "(not written: healing.updateBaseline=false, as in a pipeline; the updated copy is "
                        + esc(baseline.writtenTo()) + " - accept it with AcceptFingerprints, docs/healing.md)"
                        : "(unchanged)")
                .append(". A fingerprint is captured when an element's locator finds exactly one element; heals never"
                        + " change it.</p>\n<h3>New fingerprints</h3>\n").append(fingerprints(baseline.added(), baseline))
                .append("<h3>Changed fingerprints</h3>\n").append(fingerprints(baseline.updated(), baseline))
                .append("</body></html>\n");
        return out.toString();
    }

    private static String card(int value, String label, boolean warnIfAny) {
        String kind = warnIfAny ? (value > 0 ? " warn" : " ok") : "";
        return "  <div class=\"card" + kind + "\"><b>" + value + "</b>" + esc(label) + "</div>\n";
    }

    private static String fixTable(List<Fix> fixes, double minScore) {
        StringBuilder out = new StringBuilder("<table><thead><tr><th>Page object line or locator file</th><th>Element</th>"
                + "<th>Locator now</th><th>Locator that worked</th><th>Score vs runner-up</th><th class=\"num\">Heals</th>"
                + "<th>Scenarios</th></tr></thead><tbody>\n");
        for (Fix f : fixes) {
            out.append("<tr><td><code>").append(esc(f.file())).append("</code></td>")
                    .append("<td><b>").append(esc(f.description())).append("</b><div class=\"muted\">").append(esc(f.key()))
                    .append("</div></td>")
                    .append("<td><code class=\"old\">").append(esc(f.oldSelector())).append("</code></td>")
                    .append("<td><code class=\"new\">").append(esc(f.fix())).append("</code>")
                    .append(f.suggestion() != null ? "<div class=\"muted\">element: <code>" + esc(f.newSelector())
                            + "</code></div>" : "").append("</td>")
                    .append("<td>").append(scoreBar(f.score(), f.runnerUp(), minScore)).append("</td>")
                    .append("<td class=\"num\">").append(f.heals()).append("</td><td>")
                    .append(f.scenarios().stream().map(s -> "<div>" + esc(s) + "</div>").collect(Collectors.joining()))
                    .append("</td></tr>\n");
        }
        return out.append("</tbody></table>\n").toString();
    }

    private static String scoreBar(double score, double runnerUp, double minScore) {
        return String.format("<span class=\"score\" title=\"score %.2f, runner-up %.2f, minimum %.2f\"><span class=\"bar\">"
                        + "<span class=\"fill\" style=\"width:%d%%\"></span><span class=\"ru\" style=\"left:%d%%\"></span>"
                        + "<span class=\"min\" style=\"left:%d%%\"></span></span><b>%.2f</b><span class=\"muted\"> vs %.2f</span></span>",
                score, runnerUp, minScore, Math.round(score * 100), Math.round(runnerUp * 100), Math.round(minScore * 100),
                score, runnerUp);
    }

    private static String fingerprints(List<String> keys, Baseline baseline) {
        if (keys.isEmpty()) return "<p class=\"muted\">none</p>\n";
        StringBuilder out = new StringBuilder("<table><tbody>");
        for (String key : keys) {
            String json;
            try {
                json = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_EMPTY)
                        .writeValueAsString(baseline.fingerprints().get(key));
            } catch (IOException e) {
                json = String.valueOf(baseline.fingerprints().get(key));
            }
            out.append("<tr><td><code>").append(esc(key)).append("</code></td><td><pre class=\"fp\">").append(esc(json))
                    .append("</pre></td></tr>");
        }
        return out.append("</tbody></table>\n").toString();
    }

    private static String time(String isoTimestamp) {
        try {
            return TIME.format(java.time.OffsetDateTime.parse(isoTimestamp));
        } catch (RuntimeException notIso) {
            return isoTimestamp;
        }
    }

    private static String format(long ms) {
        if (ms < 1000) return ms + " ms";
        if (ms < 60_000) return String.format("%.1f s", ms / 1000.0);
        return String.format("%d min %d s", ms / 60_000, (ms % 60_000) / 1000);
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
