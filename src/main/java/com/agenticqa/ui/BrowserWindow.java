package com.agenticqa.ui;

import com.google.gson.JsonObject;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Maximizes a page's window and makes the page fill it: {@code BrowserWindow.maximize(page)}, {@code resize(page)}.
 * Uses the Chrome DevTools Protocol, so chromium only; other browsers log a note.
 */
public final class BrowserWindow {

    /** Each page's window frame size, measured before maximizing (weak keys, synchronized for parallel scenarios). */
    private static final Map<Page, int[]> FRAMES = Collections.synchronizedMap(new WeakHashMap<>());

    private BrowserWindow() {}

    /** Maximizes the page's window, like its maximize button. */
    public static void maximize(Page page) {
        frame(page);
        setWindowState(page, "maximized");
    }

    /**
     * Makes a fixed-size page fill its window (it keeps its old size when the window grows), re-maximizing the window
     * if it was maximized; a page without a fixed size already follows its window.
     */
    public static void resize(Page page) {
        if (page.viewportSize() == null) return;
        int[] frame = frame(page);
        int width = intOf(page, "() => outerWidth") - frame[0];
        int height = intOf(page, "() => outerHeight") - frame[1];
        boolean maximized = "maximized".equals(windowState(page));
        page.setViewportSize(width, height);
        if (maximized) setWindowState(page, "maximized");
    }

    /** The page's window frame, measured on first use, while the window still has the size Playwright gave it. */
    private static int[] frame(Page page) {
        return FRAMES.computeIfAbsent(page, p -> {
            List<?> size = (List<?>) p.evaluate("() => [outerWidth - innerWidth, outerHeight - innerHeight]");
            return new int[] {((Number) size.get(0)).intValue(), ((Number) size.get(1)).intValue()};
        });
    }

    private static int intOf(Page page, String script) {
        return ((Number) page.evaluate(script)).intValue();
    }

    /** @return the window state ("normal", "maximized", ...), or null if it cannot be read */
    private static String windowState(Page page) {
        try {
            CDPSession session = page.context().newCDPSession(page);
            try {
                JsonObject params = new JsonObject();
                params.addProperty("windowId", windowId(session));
                return session.send("Browser.getWindowBounds", params)
                        .getAsJsonObject("bounds").get("windowState").getAsString();
            } finally {
                session.detach();
            }
        } catch (PlaywrightException e) {
            return null;
        }
    }

    private static void setWindowState(Page page, String state) {
        try {
            CDPSession session = page.context().newCDPSession(page);
            try {
                JsonObject bounds = new JsonObject();
                bounds.addProperty("windowState", state);
                JsonObject params = new JsonObject();
                params.addProperty("windowId", windowId(session));
                params.add("bounds", bounds);
                session.send("Browser.setWindowBounds", params);
            } finally {
                session.detach();
            }
        } catch (PlaywrightException e) {
            System.out.println("[BROWSER] could not set the window " + state + " (chromium only): "
                    + e.getMessage().lines().findFirst().orElse(""));
        }
    }

    private static int windowId(CDPSession session) {
        return session.send("Browser.getWindowForTarget").get("windowId").getAsInt();
    }
}
