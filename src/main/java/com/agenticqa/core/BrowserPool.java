package com.agenticqa.core;

import com.agenticqa.Config;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * One browser per worker thread, reused by its scenarios (Playwright objects are not thread-safe); each scenario
 * gets its own context. A crashed browser is replaced; all are closed when the JVM exits.
 */
public final class BrowserPool {

    private static final ThreadLocal<Worker> WORKER = new ThreadLocal<>();
    private static final List<Worker> ALL = new CopyOnWriteArrayList<>();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(BrowserPool::closeAll, "browser-pool-shutdown"));
    }

    /** Utility class, not instantiable. */
    private BrowserPool() {}

    /** The Playwright instance and browser of one thread. */
    private record Worker(Playwright playwright, Browser browser) {}

    /** The calling thread's browser, launched on first use. */
    public static Browser browser() {
        Worker worker = WORKER.get();
        if (worker != null && worker.browser().isConnected()) return worker.browser();
        if (worker != null) close(worker); // crashed or closed: start a new one
        worker = launch();
        WORKER.set(worker);
        ALL.add(worker);
        return worker.browser();
    }

    /** True if ui.maximize is on and the run is headed (a headless browser has no window to maximize). */
    public static boolean maximized() {
        return maximized(Config.isMaximize(), Config.isHeadless());
    }

    /** True if maximize is on and the run is headed. */
    public static boolean maximized(boolean maximize, boolean headless) {
        return maximize && !headless;
    }

    private static Worker launch() {
        String name = Config.getBrowser().toLowerCase();
        Playwright playwright = Playwright.create();
        BrowserType type = switch (name) {
            case "chromium", "edge" -> playwright.chromium();
            case "firefox" -> playwright.firefox();
            case "webkit" -> playwright.webkit();
            default -> {
                playwright.close();
                throw new IllegalArgumentException("ui.browser=" + name + ": use chromium, edge, firefox or webkit");
            }
        };
        BrowserType.LaunchOptions launch = new BrowserType.LaunchOptions()
                .setHeadless(Config.isHeadless())
                .setSlowMo(Config.getSlowMoMs());
        if (name.equals("edge")) launch.setChannel("msedge"); // the installed Microsoft Edge, not a download
        if (name.equals("chromium") || name.equals("edge")) {
            List<String> args = new ArrayList<>(List.of("--disable-dev-shm-usage")); // needed inside containers
            if (maximized()) args.add("--start-maximized");
            launch.setArgs(args);
        }
        System.out.printf("[BROWSER] %s launched for thread %s%n", name, Thread.currentThread().getName());
        return new Worker(playwright, type.launch(launch));
    }

    private static void close(Worker worker) {
        ALL.remove(worker);
        try {
            worker.browser().close();
        } catch (RuntimeException ignored) {
            // best effort
        }
        try {
            worker.playwright().close();
        } catch (RuntimeException ignored) {
            // best effort
        }
    }

    /** Closes every browser; runs when the JVM exits, after all scenarios finished. */
    private static void closeAll() {
        for (Worker worker : ALL) close(worker);
    }
}
