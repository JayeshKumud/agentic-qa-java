package com.agenticqa.pages;

import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.core.TestSession;
import com.agenticqa.healing.Healer;
import com.agenticqa.pages.shared.WindowNavigator;
import com.microsoft.playwright.Page;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.InvocationTargetException;

/**
 * Creates each page object once per scenario, on first use: {@code PageComponentFactory.get(HomePage.class)}.
 * Pages live in the scenario's session, so parallel scenarios never share them.
 */
@Slf4j
public final class PageComponentFactory {

    private PageComponentFactory() {}

    /** The scenario's page object of this type, created on first use. */
    public static <T extends PageComponent> T get(Class<T> pageToCreate) {
        return get(pageToCreate, TestSession.current());
    }

    /** Like {@link #get(Class)}, for a given session ({@link Pages} has it injected). */
    public static <T extends PageComponent> T get(Class<T> pageToCreate, TestSession session) {
        return session.pageComponent(pageToCreate, () -> create(pageToCreate, session));
    }

    /** Calls the page's {@code (Page, Healer)} constructor with the session's page and healer. */
    private static <T extends PageComponent> T create(Class<T> pageToCreate, TestSession session) {
        try {
            return checked(pageToCreate.getConstructor(Page.class, Healer.class)
                    .newInstance(session.page(), session.healer()));
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(pageToCreate.getSimpleName()
                    + " needs a public constructor (Page page, Healer healer)", e);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("The constructor of " + pageToCreate.getSimpleName() + " failed: "
                    + e.getCause(), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot create " + pageToCreate.getSimpleName() + ": " + e, e);
        }
    }

    /**
     * Full-page PNG of the window the scenario is on ({@link WindowNavigator#current()}), or of the first window if
     * that one is closed. Fails if the scenario has not opened a browser page.
     */
    public static byte[] takeScreenshot() {
        return takeScreenshot(true);
    }

    /** Like {@link #takeScreenshot()}; {@code fullPage} false takes the visible part only. */
    public static byte[] takeScreenshot(boolean fullPage) {
        TestSession session = TestSession.current();
        if (!session.hasPage()) {
            throw new IllegalStateException("No screenshot: this scenario has not opened a browser page");
        }
        WindowNavigator windows = session.kept(WindowNavigator.class);
        Page window = windows != null ? windows.current().window() : session.page();
        if (window == null || window.isClosed()) {
            log.warn("The current window is closed: the screenshot shows the scenario's first window");
            window = session.page();
        }
        return screenshot(window, fullPage);
    }

    /** Full-page PNG of a page object's window: {@code takeScreenshot(pages.price())}. */
    public static byte[] takeScreenshot(PageComponent page) {
        return takeScreenshot(page, true);
    }

    /** PNG of a page object's window; {@code fullPage} false takes the visible part only. */
    public static byte[] takeScreenshot(PageComponent page, boolean fullPage) {
        Page window = page.window();
        if (window.isClosed()) {
            throw new IllegalStateException("No screenshot: the window of " + page.getClass().getSimpleName()
                    + " is closed");
        }
        return screenshot(window, fullPage);
    }

    private static byte[] screenshot(Page window, boolean fullPage) {
        byte[] png = window.screenshot(new Page.ScreenshotOptions().setFullPage(fullPage));
        log.info("Screenshot of '{}' ({}, {} bytes)", window.title(), fullPage ? "full page" : "visible part",
                png.length);
        return png;
    }

    /** Fails clearly if a new page object's {@code window()} or {@code healer()} returns null. */
    public static <T extends PageComponent> T checked(T page) {
        String name = page.getClass().getSimpleName();
        if (page.window() == null) {
            throw new IllegalStateException(name + ".window() returned null: keep the constructor's Page "
                    + "(this.plainPage = HealingPage.plain(page)) and return it from window()");
        }
        if (page.healer() == null) {
            throw new IllegalStateException(name + ".healer() returned null: keep the constructor's Healer and "
                    + "return it from healer()");
        }
        return page;
    }
}
