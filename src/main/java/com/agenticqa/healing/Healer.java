package com.agenticqa.healing;

import com.agenticqa.Config;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves a scenario's elements: a selector that matches saves its fingerprint; one that matches nothing is
 * healed with the best-scoring element if it is clearly best, else Playwright fails as usual. Heals are reused.
 */
public class Healer {

    /** The best candidate must beat the runner-up by at least this much, otherwise the choice is a guess. */
    static final double MIN_MARGIN = 0.15;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Collects every element on the page with its fingerprint and a selector that finds exactly it. */
    private static final String CANDIDATES_JS = """
            () => {
              const capture = %s;
              const unique = sel => { try { return document.querySelectorAll(sel).length === 1; } catch (e) { return false; } };
              const selectorFor = el => {
                if (el.id && unique('#' + CSS.escape(el.id))) return '#' + CSS.escape(el.id);
                const tag = el.tagName.toLowerCase();
                const name = el.getAttribute('name');
                if (name) { const s = tag + '[name="' + CSS.escape(name) + '"]'; if (unique(s)) return s; }
                const parts = [];
                for (let e = el; e && e.nodeType === 1 && e !== document.documentElement; e = e.parentElement) {
                  if (e !== el && e.id && unique('#' + CSS.escape(e.id))) { parts.unshift('#' + CSS.escape(e.id)); break; }
                  let i = 1;
                  for (let s = e.previousElementSibling; s; s = s.previousElementSibling) if (s.tagName === e.tagName) i++;
                  parts.unshift(e.tagName.toLowerCase() + ':nth-of-type(' + i + ')');
                }
                return parts.join(' > ');
              };
              return [...document.body.querySelectorAll('*')].slice(0, 3000)
                .filter(el => !['script', 'style', 'template'].includes(el.tagName.toLowerCase()))
                .map(el => ({ fingerprint: capture(el), selector: selectorFor(el) }));
            }""".formatted(Fingerprint.CAPTURE_JS);

    private final FingerprintStore store;
    private final Map<String, String> healedSelectors = new HashMap<>();
    private final List<HealEvent> events = new ArrayList<>();
    private final List<ElementLookup> lookups = new ArrayList<>();

    /** How many lookups are kept; a failed step needs only the last few. */
    static final int MAX_LOOKUPS = 20;

    /** Creates the healer of one scenario, with the healing settings of the active environment. */
    public Healer() {
        this(FingerprintStore.at(Config.getFingerprintsFile()));
    }

    /** A healer with its own baseline, for unit tests. */
    public Healer(FingerprintStore store) {
        this.store = store;
    }

    /** Heals of this scenario so far; empty if none. */
    public synchronized List<HealEvent> events() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    /** The last element lookups (at most {@value #MAX_LOOKUPS}), oldest first; logged when a step fails. */
    public synchronized List<ElementLookup> lookups() {
        return Collections.unmodifiableList(new ArrayList<>(lookups));
    }

    /** Records a lookup, also of elements not healed, so a failed step shows what it looked for. */
    public synchronized void record(Page page, String key, String description, String selector, String outcome) {
        if (lookups.size() == MAX_LOOKUPS) lookups.remove(0);
        lookups.add(new ElementLookup(key, description, selector, outcome, page));
    }

    /** Finds a locator file entry's element, healing it when needed. */
    public Locator resolve(Page page, SmartLocator element) {
        String file = "locators/" + element.key().split("\\.")[0] + ".json";
        return resolve(page, new ElementDefinition(element.key(), element.description(), element.selector(), file,
                null), true);
    }

    /**
     * Finds an element, healing it when needed; {@code mayHeal} is false for calls that may rightly find nothing
     * (count, isVisible, waitFor hidden).
     */
    public synchronized Locator resolve(Page page, ElementDefinition element, boolean mayHeal) {
        Locator original = element.locator() != null ? element.locator() : page.locator(element.selector());
        if (!Config.isHealingEnabled()) {
            record(page, element, element.selector(), "healing is off (healing.enabled=false)");
            return original;
        }

        String healed = healedSelectors.get(element.key());
        if (healed != null) {
            record(page, element, healed, "healed earlier in this scenario from '" + element.selector() + "'");
            return page.locator(healed);
        }

        if (!mayHeal) {
            record(page, element, element.selector(),
                    "checked as it is: a count, isVisible or a wait for hidden never starts a heal");
            return original;
        }

        if (appears(original)) {
            int count = original.count();
            if (count == 1) capture(element.key(), original);
            record(page, element, element.selector(), count == 1 ? "found 1 element"
                    : "found " + count + " elements (an action needs exactly 1, make the selector more specific)");
            return original;
        }
        return heal(page, element, original);
    }

    private void record(Page page, ElementDefinition element, String selector, String outcome) {
        record(page, element.key(), element.description(), selector, outcome);
    }

    /** Logs why healing failed, records the lookup and returns the original locator. */
    private Locator cannotHeal(Page page, ElementDefinition element, Locator original, String reason) {
        log("cannot heal %s: %s", element.description(), reason);
        record(page, element, element.selector(), "found nothing within " + Config.getProbeTimeoutMs()
                + " ms; cannot heal: " + reason);
        return original;
    }

    /** Waits up to the probe timeout for the selector to match something. */
    private boolean appears(Locator locator) {
        try {
            locator.first().waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.ATTACHED).setTimeout(Config.getProbeTimeoutMs()));
            return true;
        } catch (PlaywrightException timeout) {
            return false;
        }
    }

    /** Saves the fingerprint of an element whose selector works. */
    private void capture(String key, Locator locator) {
        try {
            Object raw = locator.evaluate(Fingerprint.CAPTURE_JS);
            store.put(key, MAPPER.convertValue(raw, Fingerprint.class));
        } catch (PlaywrightException ignored) {
            // the page navigated in between; the next resolve captures it
        }
    }

    /** The element that best matches the stored fingerprint, or the original locator if no safe match. */
    private Locator heal(Page page, ElementDefinition element, Locator original) {
        Fingerprint expected = store.get(element.key());
        if (expected == null) {
            return cannotHeal(page, element, original, "'" + element.selector()
                    + "' found nothing and there is no baseline fingerprint yet");
        }

        List<Candidate> ranked;
        try {
            ranked = candidates(page, expected);
        } catch (PlaywrightException navigated) {
            // "Execution context was destroyed": the page navigated during the scan, for example a login
            // redirect. Wait for the new page; the element may be there now, otherwise scan the new page once.
            if (!waitForNewPage(page)) {
                return cannotHeal(page, element, original, "the page kept navigating: " + firstLine(navigated));
            }
            if (appears(original)) {
                record(page, element, element.selector(), "found after the page finished navigating");
                return original;
            }
            try {
                ranked = candidates(page, expected);
            } catch (PlaywrightException again) {
                return cannotHeal(page, element, original, "the page kept navigating: " + firstLine(again));
            }
        }
        if (ranked.isEmpty()) {
            return cannotHeal(page, element, original, "the page has no elements");
        }
        Candidate best = ranked.get(0);
        double runnerUp = ranked.size() > 1 ? ranked.get(1).score() : 0;

        if (best.score() < Config.getMinScore()) {
            return cannotHeal(page, element, original, String.format("best match '%s' scores %.2f, below the minimum %.2f",
                    best.selector(), best.score(), Config.getMinScore()));
        }
        if (best.score() - runnerUp < MIN_MARGIN) {
            return cannotHeal(page, element, original, String.format("'%s' (%.2f) and '%s' (%.2f) are too similar to choose safely",
                    best.selector(), best.score(), ranked.get(1).selector(), runnerUp));
        }

        // a page object's locator is fixed with Playwright code
        String suggestion = element.locator() != null ? suggest(page, best.selector()) : null;
        HealEvent event = new HealEvent(element.key(), element.description(), element.file(), element.selector(),
                best.selector(), round(best.score()), round(runnerUp), page.url(), OffsetDateTime.now().toString(),
                suggestion);
        events.add(event);
        healedSelectors.put(element.key(), best.selector());
        log("HEALED %s - update %s", event.summary(), element.file());
        record(page, element, best.selector(), "HEALED from '" + element.selector() + "' (score " + round(best.score()) + ")");
        appendToReport(event);
        return page.locator(best.selector());
    }

    /**
     * Playwright code for a healed element: the first getBy* hint that finds only it, else page.locator(selector).
     */
    @SuppressWarnings("unchecked")
    static String suggest(Page page, String selector) {
        Locator found = page.locator(selector);
        try {
            List<List<String>> hints = (List<List<String>>) found.evaluate(Fingerprint.LOCATOR_HINTS_JS);
            for (List<String> hint : hints) {
                Hint candidate = hint(page, hint);
                if (candidate == null || candidate.locator().count() != 1) continue;
                Object same = candidate.locator().evaluate("(el, s) => el === document.querySelector(s)", selector);
                if (Boolean.TRUE.equals(same)) return candidate.code();
            }
        } catch (PlaywrightException changed) {
            // the page changed: fall back to the selector
        }
        return "page.locator(" + javaString(selector) + ")";
    }

    /** A locator hint as a locator and as the code that makes it; null for an unknown method or role. */
    private static Hint hint(Page page, List<String> hint) {
        String method = hint.get(0);
        String value = hint.get(1);
        String text = javaString(value);
        switch (method) {
            case "getByTestId":
                return new Hint(page.getByTestId(value), "page.getByTestId(" + text + ")");
            case "getByRole": {
                AriaRole role = roleOf(value);
                if (role == null) return null;
                String name = hint.get(2);
                return new Hint(page.getByRole(role, new Page.GetByRoleOptions().setName(name).setExact(true)),
                        "page.getByRole(AriaRole." + role.name() + ", new Page.GetByRoleOptions().setName("
                                + javaString(name) + ").setExact(true))");
            }
            case "getByLabel":
                return new Hint(page.getByLabel(value, new Page.GetByLabelOptions().setExact(true)),
                        "page.getByLabel(" + text + ", new Page.GetByLabelOptions().setExact(true))");
            case "getByPlaceholder":
                return new Hint(page.getByPlaceholder(value, new Page.GetByPlaceholderOptions().setExact(true)),
                        "page.getByPlaceholder(" + text + ", new Page.GetByPlaceholderOptions().setExact(true))");
            case "getByAltText":
                return new Hint(page.getByAltText(value, new Page.GetByAltTextOptions().setExact(true)),
                        "page.getByAltText(" + text + ", new Page.GetByAltTextOptions().setExact(true))");
            case "getByTitle":
                return new Hint(page.getByTitle(value, new Page.GetByTitleOptions().setExact(true)),
                        "page.getByTitle(" + text + ", new Page.GetByTitleOptions().setExact(true))");
            case "getByText":
                return new Hint(page.getByText(value, new Page.GetByTextOptions().setExact(true)),
                        "page.getByText(" + text + ", new Page.GetByTextOptions().setExact(true))");
            default:
                return null;
        }
    }

    /** The AriaRole of a role name ("button", "columnheader"), or null if Playwright has none. */
    private static AriaRole roleOf(String role) {
        try {
            return AriaRole.valueOf(role.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /** A Java string literal. */
    static String javaString(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                default -> {
                    if (c < 0x20 || c > 0x7e) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }

    private record Hint(Locator locator, String code) {}

    /** Scores every element of the page against the fingerprint, best first. */
    @SuppressWarnings("unchecked")
    private List<Candidate> candidates(Page page, Fingerprint expected) {
        List<Map<String, Object>> raw = (List<Map<String, Object>>) page.evaluate(CANDIDATES_JS);
        List<Candidate> result = new ArrayList<>();
        for (Map<String, Object> entry : raw) {
            Fingerprint fp = MAPPER.convertValue(entry.get("fingerprint"), Fingerprint.class);
            result.add(new Candidate((String) entry.get("selector"), HealingScorer.score(expected, fp)));
        }
        result.sort(Comparator.comparingDouble(Candidate::score).reversed());
        return result;
    }

    /** Appends one JSON line to the report file (synchronized: all scenarios share it). */
    private void appendToReport(HealEvent event) {
        Path file = Paths.get(Config.getHealingReportFile());
        synchronized (Healer.class) {
            try {
                if (file.getParent() != null) Files.createDirectories(file.getParent());
                Files.writeString(file, MAPPER.writeValueAsString(event) + System.lineSeparator(),
                        StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (JsonProcessingException e) {
                throw new UncheckedIOException(e);
            } catch (IOException e) {
                log("could not write %s: %s", file, e.getMessage());
            }
        }
    }

    /** Waits until a page that replaced the scanned one has loaded; false if closed or too slow. */
    private static boolean waitForNewPage(Page page) {
        try {
            page.waitForLoadState();
            return !page.isClosed();
        } catch (PlaywrightException e) {
            return false;
        }
    }

    private static String firstLine(PlaywrightException e) {
        return e.getMessage() == null ? "" : e.getMessage().lines().findFirst().orElse("");
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static void log(String format, Object... args) {
        System.out.println("[HEAL] " + String.format(format, args));
    }

    /** A page element and its similarity to the baseline (0..1). */
    private record Candidate(String selector, double score) {}
}
