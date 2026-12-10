package com.agenticqa.core;

import com.agenticqa.Config;
import com.agenticqa.pages.PageComponent;
import com.agenticqa.healing.ElementLookup;
import com.agenticqa.healing.HealEvent;
import com.agenticqa.healing.Healer;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Tracing;
import com.microsoft.playwright.Video;
import com.microsoft.playwright.assertions.PlaywrightAssertions;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The framework's state of one scenario: browser page, healer, page objects and grid choices (test data is in
 * ScenarioContext). Pico creates one per scenario; the browser context starts on first use of {@link #page()}.
 */
public class TestSession {

    /** The session of the scenario running on each thread, so static code finds it. */
    private static final ThreadLocal<TestSession> CURRENT = new ThreadLocal<>();

    /** The trace and video kept when the session closed; null if not kept. */
    public record SavedFiles(Path trace, Path video) {}

    /** Objects that live as long as the scenario, by type ({@link #keep}). */
    private final Map<Class<?>, Object> kept = new HashMap<>();
    private final Map<Class<? extends PageComponent>, PageComponent> pageComponents = new HashMap<>();
    /** Per window: the column that picks its grid ({@link #useGrid}); no entry = the window's only grid. */
    private final Map<Page, String> gridColumns = new IdentityHashMap<>();
    /** Per window: the locator name of the container that picks its grid ({@link #useGridIn}). */
    private final Map<Page, String> gridContainers = new IdentityHashMap<>();

    private BrowserContext context;
    private Page page;
    private Healer healer;
    private String scenarioName = "scenario";

    /** Remembers the scenario name, used to name the trace file. */
    public void scenarioName(String name) {
        this.scenarioName = name;
    }

    /** Keeps an object for the scenario, so static code finds it with {@link #kept} (WindowNavigator does this). */
    public synchronized <T> void keep(Class<T> type, T object) {
        kept.put(type, type.cast(object));
    }

    /** An object kept with {@link #keep}, or null. */
    public synchronized <T> T kept(Class<T> type) {
        return type.cast(kept.get(type));
    }

    /** The scenario's browser page, created on first use. */
    public synchronized Page page() {
        if (page == null) page = context().newPage();
        return page;
    }

    /** True if a page was opened, so hooks never open one just for a screenshot. */
    public synchronized boolean hasPage() {
        return page != null;
    }

    /** The scenario's self-healing engine, created on first use. */
    public synchronized Healer healer() {
        if (healer == null) healer = new Healer();
        return healer;
    }

    /** Locators healed in this scenario; empty if none. */
    public synchronized List<HealEvent> healEvents() {
        return healer == null ? List.of() : healer.events();
    }

    /** The last element lookups of this scenario, oldest first. */
    public synchronized List<ElementLookup> elementLookups() {
        return healer == null ? List.of() : healer.lookups();
    }

    /** Makes this the current session of this thread; TestInitializeHooks calls it, {@link #close} undoes it. */
    public void bindToCurrentThread() {
        CURRENT.set(this);
    }

    /**
     * The session of the scenario on this thread, for code Pico does not create; the same object Pico injects.
     * Fails if no scenario is running on this thread.
     */
    public static TestSession current() {
        TestSession session = CURRENT.get();
        if (session == null) {
            throw new IllegalStateException("No scenario is running on this thread. TestSession.current() works"
                    + " inside a scenario, after TestInitializeHooks.bindSession has bound the session, and only on the scenario's thread.");
        }
        return session;
    }

    /**
     * True if a scenario runs on this thread and has opened a browser page; false for API-only scenarios and outside
     * a scenario. Never opens a page.
     */
    public static boolean isBrowserTest() {
        TestSession session = CURRENT.get();
        return session != null && session.hasPage();
    }

    /** The browser page of the scenario on this thread, opened on first use. */
    public static Page currentPage() {
        return current().page();
    }

    /** The scenario's page object of a type, created with {@code create} on first use. */
    public synchronized <T extends PageComponent> T pageComponent(Class<T> type, Supplier<T> create) {
        PageComponent existing = pageComponents.get(type);
        if (existing == null) {
            existing = create.get();
            pageComponents.put(type, existing);
        }
        return type.cast(existing);
    }

    /** Stores a page object made elsewhere (for example a window the app opened), replacing one of that type. */
    public synchronized <T extends PageComponent> T putPageComponent(Class<T> type, T page) {
        pageComponents.put(type, page);
        return page;
    }

    /** The page object of a type if the scenario has one; never creates one. */
    public synchronized <T extends PageComponent> T knownPageComponent(Class<T> type) {
        return type.cast(pageComponents.get(type));
    }

    /**
     * On this window, grid() means the grid with this column (step "I use the grid with column ...");
     * null = its only grid again. Replaces a container choice.
     */
    public synchronized void useGrid(Page window, String column) {
        gridContainers.remove(window);
        if (column == null) gridColumns.remove(window);
        else gridColumns.put(window, column);
    }

    /**
     * On this window, grid() means the grid in this container, a locator name of the page object (step "I use the
     * grid in ..."); null = its only grid again. Replaces a column choice.
     */
    public synchronized void useGridIn(Page window, String containerName) {
        gridColumns.remove(window);
        if (containerName == null) gridContainers.remove(window);
        else gridContainers.put(window, containerName);
    }

    /** The container chosen for a window with {@link #useGridIn}, or null. */
    public synchronized String gridContainer(Page window) {
        return gridContainers.get(window);
    }

    /** The container chosen for a window in the scenario on this thread, or null. */
    public static String chosenGridContainer(Page window) {
        TestSession session = CURRENT.get();
        return session == null ? null : session.gridContainer(window);
    }

    /** The column chosen for a window with {@link #useGrid}, or null. */
    public synchronized String gridColumn(Page window) {
        return gridColumns.get(window);
    }

    /** The column chosen for a window in the scenario on this thread, or null. */
    public static String chosenGridColumn(Page window) {
        TestSession session = CURRENT.get();
        return session == null ? null : session.gridColumn(window);
    }

    /** The browser context, started on first use. */
    private synchronized BrowserContext context() {
        if (context == null) startBrowser();
        return context;
    }

    /**
     * Opens a context in this thread's browser with tracing (and video unless ui.video=off) and all page settings.
     */
    private void startBrowser() {
        Browser browser = BrowserPool.browser();
        boolean maximized = BrowserPool.maximized();
        int width = Config.getViewportWidth();
        int height = Config.getViewportHeight();
        Browser.NewContextOptions options = new Browser.NewContextOptions()
                .setBaseURL(Config.getBaseUrl())
                .setIgnoreHTTPSErrors(Config.isIgnoreHttpsErrors());
        if (!Config.getPermissions().isEmpty()) {
            options.setPermissions(Config.getPermissions()); // no Allow/Block prompt, also in new windows
        }
        if (maximized) {
            options.setViewportSize(null); // the page uses the real, maximized window size
        } else {
            options.setViewportSize(width, height);
        }
        if (Config.recordsVideo()) {
            options.setRecordVideoDir(ScenarioArtifacts.VIDEO_RECORDING_DIR);
            if (!maximized) {
                options.setRecordVideoSize(width, height); // full size, not scaled down
            }
        }
        context = browser.newContext(options);
        context.setDefaultTimeout(Config.getActionMs());
        context.setDefaultNavigationTimeout(Config.getNavigationMs());
        PlaywrightAssertions.setDefaultAssertionTimeout(Config.getAssertionMs()); // assertThat would otherwise use 5 s
        context.tracing().start(new Tracing.StartOptions()
                .setScreenshots(true).setSnapshots(true).setSources(false));
    }

    /**
     * Saves the trace and video if needed and closes the context; the browser stays for the next scenario.
     * Each step is tried separately, so cleanup never hides the real result.
     */
    public synchronized SavedFiles close(boolean failed) {
        ScenarioArtifacts artifacts = new ScenarioArtifacts(scenarioName);
        Path trace = context == null ? null : artifacts.stopTrace(context, failed);
        Video video = ScenarioArtifacts.videoOf(page);
        quietly(() -> { if (context != null) context.close(); }); // closing finishes writing the video
        Path keptVideo = artifacts.keepVideo(video, failed);
        context = null;
        page = null;
        pageComponents.clear();
        gridColumns.clear();
        gridContainers.clear();
        if (CURRENT.get() == this) CURRENT.remove(); // the next scenario on this thread cannot see this one
        return new SavedFiles(trace, keptVideo);
    }

    /** Runs cleanup code and ignores failures. */
    private static void quietly(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ignored) {
            // best effort
        }
    }
}
