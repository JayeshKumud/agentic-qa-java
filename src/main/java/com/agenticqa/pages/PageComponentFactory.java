package com.agenticqa.pages;

import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.core.TestSession;
import com.agenticqa.healing.Healer;
import com.agenticqa.pages.shared.WindowNavigator;
import com.microsoft.playwright.Page;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.InvocationTargetException;

/**
 * Creates page objects for the running scenario and hands out the same instance on every call, from anywhere:
 * <pre>
 * private HomePage homePage() {
 *     return PageComponentFactory.get(HomePage.class);
 * }
 * </pre>
 * A page is created on first use, through its {@code (Page, Healer)} constructor, with the scenario's browser
 * page and healer. API-only scenarios that never ask for a page therefore never start a browser.
 * <p>
 * The factory keeps no state: it finds the scenario with {@link TestSession#current()}, and the created pages live
 * in that session, so they are dropped when the session closes. Parallel scenarios never share pages, and the
 * next scenario on the same thread never gets a page of a closed browser.
 */
@Slf4j
public final class PageComponentFactory {

    private PageComponentFactory() {}

    /**
     * The page object of a type, created on first use in this scenario.
     *
     * @param pageToCreate the page class, for example HomePage.class
     * @param <T>          the page type
     * @return the scenario's instance of that page
     * @throws IllegalStateException if no scenario is running on this thread, or the page cannot be created
     */
    public static <T extends PageComponent> T get(Class<T> pageToCreate) {
        return get(pageToCreate, TestSession.current());
    }

    /**
     * The page object of a type in the given scenario, created on first use. Used by {@link Pages}, which has the
     * session injected and so needs no {@link TestSession#current()} lookup.
     *
     * @param pageToCreate the page class, for example HomePage.class
     * @param session      the scenario's session
     * @param <T>          the page type
     * @return the scenario's instance of that page
     * @throws IllegalStateException if the page cannot be created
     */
    public static <T extends PageComponent> T get(Class<T> pageToCreate, TestSession session) {
        return session.pageComponent(pageToCreate, () -> create(pageToCreate, session));
    }

    /**
     * Calls the page's {@code (Page, Healer)} constructor with the session's page and healer.
     *
     * @param pageToCreate the page class
     * @param session      the scenario's session
     * @param <T>          the page type
     * @return the new page
     */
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
     * A PNG of the whole page in the window the running scenario is on: the window steps last opened or switched to
     * ({@link WindowNavigator#current()}), or the first window if that one was closed or none was opened.
     * <pre>
     * byte[] png = PageComponentFactory.takeScreenshot();
     * scenario.attach(png, "image/png", "after search");
     * </pre>
     *
     * @return the PNG bytes
     * @throws IllegalStateException if no scenario is running on this thread, or it has not opened a browser page
     */
    public static byte[] takeScreenshot() {
        return takeScreenshot(true);
    }

    /**
     * A PNG of the window the running scenario is on, like {@link #takeScreenshot()}.
     *
     * @param fullPage true for the whole scrollable page, false for the visible part only
     * @return the PNG bytes
     * @throws IllegalStateException if no scenario is running on this thread, or it has not opened a browser page
     */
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

    /**
     * A PNG of the whole page in a page object's window, for example {@code takeScreenshot(pages.price())}.
     *
     * @param page the page object
     * @return the PNG bytes
     * @throws IllegalStateException if the page object's window is closed
     */
    public static byte[] takeScreenshot(PageComponent page) {
        return takeScreenshot(page, true);
    }

    /**
     * A PNG of a page object's window.
     *
     * @param page     the page object
     * @param fullPage true for the whole scrollable page, false for the visible part only
     * @return the PNG bytes
     * @throws IllegalStateException if the page object's window is closed
     */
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

    /**
     * Fails clearly when a new page object cannot be used, instead of a NullPointerException later: its
     * {@link PageComponent#window()} and {@link PageComponent#healer()} must return what its constructor got.
     *
     * @param page the page object just created
     * @param <T>  the page type
     * @return the page object
     * @throws IllegalStateException if window() or healer() is null
     */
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
