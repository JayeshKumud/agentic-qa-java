package com.agenticqa.pages.shared;

import lombok.extern.slf4j.Slf4j;
import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.PageComponentFactory;
import com.agenticqa.pages.Pages;
import com.agenticqa.pages.Window;
import com.agenticqa.pages.femodule.PricePage;
import com.agenticqa.ui.BrowserWindow;
import com.agenticqa.Config;
import com.agenticqa.core.TestSession;
import com.agenticqa.healing.Healer;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;

import java.lang.reflect.InvocationTargetException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Moves a scenario between windows; {@link #current()} is the window steps, grid steps and screenshots use.
 * Which method to use is in docs/windows.md. One per scenario (Pico), so no ThreadLocal.
 */
@Slf4j
public class WindowNavigator {

    private final TestSession session;
    private final Pages pages;
    /** Page objects of the app's windows opened in this scenario. */
    private final Map<Window, PageComponent> opened = new EnumMap<>(Window.class);
    /** Windows opened in this scenario, by title. */
    private final Map<String, Page> windows = new LinkedHashMap<>();
    /** The window steps are on; null means the home page. */
    private PageComponent current;

    /** Pico injects the session and page objects; the navigator registers itself for {@code takeScreenshot()}. */
    public WindowNavigator(TestSession session, Pages pages) {
        this.session = session;
        this.pages = pages;
        session.keep(WindowNavigator.class, this);   // so static code (PageComponentFactory.takeScreenshot) finds it
    }

    /** The page object of the last window opened or switched to, else the home page. Never opens or switches. */
    public PageComponent current() {
        return current != null ? current : pages.home();
    }

    /**
     * Goes to an app window, opening it from the current window's dropdown if needed, then checks its title and
     * page object. Returns that page object, now current.
     */
    public <T extends PageComponent> T switchToWindow(Window window) {
        if (window == Window.HOME) return makeCurrent(pages.home());
        PageComponent target = opened.get(window);
        if (target == null || target.window().isClosed()) {
            PageComponent from = current();
            Page shown = openWindow(() -> from.selectDropdownOption(window.text()), window.text(), from::verifyDisplayed);
            BrowserWindow.maximize(shown);
            BrowserWindow.resize(shown);
            target = keep(window.page(), create(window.page(), shown, from.healer()));
            target.verifyDisplayed();   // the window's own check, for example PricePage: Search Data button
            opened.put(window, target);
        }
        return makeCurrent(target);
    }

    /**
     * Runs an action that opens a window (new tab, reused, or same tab), waits for it, checks its title and makes
     * it current. {@code title} null accepts any new tab.
     */
    public Page open(Runnable openAction, String title) {
        return open(openAction, title, null);
    }

    /** {@link #open(Runnable, String)}, after checking the current window is ready ({@code ready}, may be null). */
    public Page open(Runnable openAction, String title, Runnable ready) {
        Page window = openWindow(openAction, title, ready);
        makeCurrent(pageObjectOf(window));
        return window;
    }

    /** Goes to an open window by title, with its page object; never opens one. */
    public Page switchTo(String title) {
        Page window = window(title);
        makeCurrent(pageObjectOf(window));
        return window;
    }

    /** Finds an open window by title without going to it; fails if none has that title. */
    public Page window(String title) {
        Page known = windows.get(title);
        if (known != null && !known.isClosed()) return known;
        for (Page page : session.page().context().pages()) {
            if (title.equals(titleOf(page))) return page;
        }
        throw new AssertionError("No open window has the title '" + title + "'. Open windows: "
                + session.page().context().pages().stream().map(WindowNavigator::titleOf).toList());
    }

    /**
     * Makes this page object's window current, with no checks: {@code windows.makeCurrent(pages.customers().open())}.
     */
    @SuppressWarnings("unchecked")
    public <T extends PageComponent> T makeCurrent(PageComponent page) {
        page.window().bringToFront();
        current = page;
        log.info("Now on the window '{}'", titleOf(page.window()));
        return (T) page;
    }

    /** Stores the page object of an opened window in the session, so pages.get(type) returns it. */
    private <T extends PageComponent> T keep(Class<T> type, PageComponent page) {
        return session.putPageComponent(type, type.cast(page));
    }

    /**
     * Opens a window and waits for it without going to it: a new tab, a reused window or the same tab with a new page
     * (then the old page object is forgotten). Checks its title and waits until it is ready.
     */
    private Page openWindow(Runnable openAction, String title, Runnable ready) {
        if (ready != null) ready.run();
        Page source = current().window();
        BrowserContext context = source.context();
        Set<Page> before = Collections.newSetFromMap(new IdentityHashMap<>());
        before.addAll(context.pages());
        String sourceTitle = titleOf(source);

        openAction.run();
        Page window = findOpened(source, sourceTitle, before, title);

        window.waitForLoadState();
        if (window == source) session.useGrid(window, null);   // replaced in place: a grid picked for the old page is gone
        // a page object here shows an old page now: switching back opens it again
        opened.values().removeIf(old -> old.window() == window);
        if (title != null) {
            CommonActions.assertTitle(window, title);
            windows.entrySet().removeIf(e -> e.getValue() == window && !e.getKey().equals(title));
            windows.put(title, window);
        }
        new SharedElements(window, session.healer()).waitUntilReady();
        return window;
    }

    /**
     * The window the action opened: a new tab, else a reused one with {@code title}, else {@code source} once it shows it.
     */
    private static Page findOpened(Page source, String sourceTitle, Set<Page> before, String title) {
        BrowserContext context = source.context();
        long end = System.currentTimeMillis() + Config.getNavigationMs();
        while (true) {
            for (Page page : context.pages()) {
                if (!before.contains(page)) {
                    log.info("'{}' opened a new window from '{}'", title == null ? page.url() : title, sourceTitle);
                    return page;
                }
            }
            if (title != null) {
                for (Page page : context.pages()) {
                    if (page != source && !page.isClosed() && title.equals(titleOf(page))) {
                        log.info("'{}' is an already open window (reused), not a new one", title);
                        return page;
                    }
                }
                if (!source.isClosed() && title.equals(titleOf(source))) {
                    log.info("'{}' replaced '{}' in the same window", title, sourceTitle);
                    return source;
                }
            }
            if (System.currentTimeMillis() >= end) {
                List<String> open = context.pages().stream().map(WindowNavigator::titleOf).toList();
                throw new AssertionError("Opened '" + (title == null ? "a window" : title) + "' from '" + sourceTitle
                        + "', but within " + Config.getNavigationMs() + " ms no new window opened"
                        + (title == null ? "" : " and no open window has the title '" + title + "'")
                        + ". Open windows: " + open);
            }
            if (!source.isClosed()) source.waitForTimeout(250);   // lets Playwright process the browser's events
            else context.pages().stream().filter(p -> !p.isClosed()).findFirst().ifPresent(p -> p.waitForTimeout(250));
        }
    }

    /** The page object of a window: the known one, its app window's, the home page, else a GenericPage. */
    private PageComponent pageObjectOf(Page window) {
        for (PageComponent page : opened.values()) {
            if (page.window() == window) return page;
        }
        String shownTitle = titleOf(window);
        for (Window app : Window.values()) {
            if (app == Window.HOME || !app.text().equals(shownTitle)) continue;
            PageComponent known = session.knownPageComponent(app.page());
            PageComponent page = known != null && known.window() == window
                    ? known   // already kept for this window
                    : keep(app.page(), create(app.page(), window, session.healer()));
            opened.put(app, page);
            log.info("Found the window '{}', opened without the navigator", app);
            return page;
        }
        if (window == session.page()) return pages.home();
        return create(GenericPage.class, window, session.healer());
    }

    /** The page's title, or "" while it is loading or closing. */
    private static String titleOf(Page page) {
        try {
            return page.isClosed() ? "" : page.title();
        } catch (PlaywrightException loadingOrClosed) {
            return "";
        }
    }

    /** Creates a page object on the given window with its (Page, Healer) constructor. */
    private static <T extends PageComponent> T create(Class<T> type, Page window, Healer healer) {
        try {
            return PageComponentFactory.checked(type.getConstructor(Page.class, Healer.class).newInstance(window, healer));
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(type.getSimpleName()
                    + " needs a public constructor (Page page, Healer healer)", e);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("The constructor of " + type.getSimpleName() + " failed: "
                    + e.getCause(), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot create " + type.getSimpleName() + ": " + e, e);
        }
    }
}
