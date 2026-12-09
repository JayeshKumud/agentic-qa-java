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
 * Moves a scenario between the app's windows, injected into step classes by PicoContainer next to {@link Pages}.
 * {@link #current()} is the page object of the window the scenario is on; every grid step, the screenshots and
 * {@code windows.current()} use that window. Which function to use (docs/windows.md):
 * <table>
 *   <caption>Functions</caption>
 *   <tr><th>Function</th><th>In one line</th><th>Opens a window?</th><th>Changes the current window?</th></tr>
 *   <tr><td>{@link #current()}</td><td>which window am I on</td><td>no</td><td>no</td></tr>
 *   <tr><td>{@link #switchToWindow(Window)}</td><td>go to an app window by name, opening it if needed</td>
 *       <td>if it is not open</td><td>yes</td></tr>
 *   <tr><td>{@link #open(Runnable, String)}</td><td>open a window with your own action and go to it</td>
 *       <td>your action does</td><td>yes</td></tr>
 *   <tr><td>{@link #switchTo(String)}</td><td>go to a window that is already open, by title</td><td>never</td><td>yes</td></tr>
 *   <tr><td>{@link #window(String)}</td><td>find an open window by title, without going to it</td><td>never</td><td>no</td></tr>
 *   <tr><td>{@link #makeCurrent(PageComponent)}</td><td>make this page object's window current</td><td>never</td><td>yes</td></tr>
 * </table>
 * <pre>
 * PricePage price = windows.switchToWindow(Window.PRICE_BOOKING);  // opens it from the home page
 * windows.switchToWindow(Window.CUSTOMER_WINDOW);                 // opens it from Price Booking
 * windows.switchToWindow(Window.PRICE_BOOKING);                   // back, already open
 * windows.switchToWindow(Window.HOME);                            // the first window
 * windows.open(() -&gt; reportLink.click(), "Report");              // a window opened by any other action
 * windows.switchTo("Report");                                     // an open window, by title
 * </pre>
 * PicoContainer creates one navigator per scenario and gives the same instance to every step class, so the
 * current window is per scenario without a ThreadLocal.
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

    /**
     * Receives the scenario's session and page objects from PicoContainer.
     *
     * @param session the per-scenario session
     * @param pages   the scenario's page objects
     */
    public WindowNavigator(TestSession session, Pages pages) {
        this.session = session;
        this.pages = pages;
        session.keep(WindowNavigator.class, this);   // so static code (PageComponentFactory.takeScreenshot) finds it
    }

    /**
     * WHICH WINDOW AM I ON: the page object of the last window opened or switched to, else the home page. Never
     * opens or switches.
     *
     * @return the current page object
     */
    public PageComponent current() {
        return current != null ? current : pages.home();
    }

    /**
     * GO TO AN APP WINDOW BY NAME, OPENING IT IF NEEDED: {@code windows.switchToWindow(Window.PRICE_BOOKING)}.
     * <ul>
     *   <li>{@link Window#HOME}: the scenario's first window.</li>
     *   <li>A window opened earlier in this scenario and still showing: brought to the front; nothing is clicked.</li>
     *   <li>Otherwise it is opened from the current window: its dropdown button is clicked, then the option
     *       {@link Window#text()}; the new window's title must be that text, then it is maximized, its page fills it,
     *       and its page object ({@link Window#page()}) checks it ({@code verifyDisplayed()}).</li>
     * </ul>
     *
     * @param window the window
     * @param <T>    the page type, taken from the variable it is assigned to
     * @return the page object of that window, now current
     * @throws AssertionError if a check fails, or the window does not open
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
     * OPEN A WINDOW WITH YOUR OWN ACTION AND GO TO IT: runs the action (a click, a navigate), waits for the window it
     * opened (a new tab, an open one reused, or the same tab with a new page), checks its title, waits until it is
     * ready and makes it current. A window whose title is one of the app's ({@link Window}) gets that window's page
     * object and is remembered, so {@link #switchToWindow} finds it; any other gets a {@link GenericPage}.
     * <pre>
     * windows.open(() -&gt; pages.home().window().getByRole(AriaRole.LINK, ...).click(), "Report");
     * </pre>
     *
     * @param openAction what opens the window
     * @param title      its expected title, and its name for {@link #switchTo}; needed when no new tab appears
     *                   (a reused window, or the same tab with a new page); null to accept any new tab
     * @return the window (the browser page)
     * @throws AssertionError if no window shows up in time, or its title is wrong
     */
    public Page open(Runnable openAction, String title) {
        return open(openAction, title, null);
    }

    /**
     * {@link #open(Runnable, String)}, after checking that the current window is ready, for an action that may run
     * before it is: {@code windows.open(() -> link.click(), "Report", () -> pricePage.verifyDisplayed())}.
     *
     * @param openAction what opens the window
     * @param title      its expected title, or null
     * @param ready      checks the current window first, or null
     * @return the window
     */
    public Page open(Runnable openAction, String title, Runnable ready) {
        Page window = openWindow(openAction, title, ready);
        makeCurrent(pageObjectOf(window));
        return window;
    }

    /**
     * GO TO A WINDOW THAT IS ALREADY OPEN, BY TITLE, however it was opened: finds it with {@link #window} and makes it
     * current, with its page object (an app window's own, else a {@link GenericPage}). Never opens one.
     *
     * @param title the window's title
     * @return the window
     * @throws AssertionError if no open window has that title
     */
    public Page switchTo(String title) {
        Page window = window(title);
        makeCurrent(pageObjectOf(window));
        return window;
    }

    /**
     * FIND AN OPEN WINDOW BY TITLE, WITHOUT GOING TO IT: from the windows the navigator opened, else from every open
     * tab. The current window does not change.
     *
     * @param title the window's title
     * @return the window (the browser page)
     * @throws AssertionError if no open window has that title
     */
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
     * MAKE THIS PAGE OBJECT'S WINDOW CURRENT: brings it to the front; no lookup, no checks. For a page a step opened
     * by its URL: {@code windows.makeCurrent(pages.customers().open())}.
     *
     * @param page the page object
     * @param <T>  its type
     * @return the page object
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
     * OPEN A WINDOW AND WAIT FOR IT, WITHOUT GOING TO IT. It does not rely on the current window being the new
     * window's opener ({@code page.waitForPopup}), because apps open windows in three ways:
     * <ol>
     *   <li>the current window opens it, or another one does (the home window may open every window): a new page
     *       appears in the browser context, whichever window opened it.</li>
     *   <li>the app reuses a window that is already open ({@code window.open(url, name)}): found by its title.</li>
     *   <li>the app loads the new page into the current window itself (Price Booking becomes Unique Window): found
     *       by its title. The old page's page object and title are then forgotten, so switching back opens it
     *       again, and a grid picked for the old page no longer applies.</li>
     * </ol>
     * Then it waits for the window to load, checks its title and waits until it is ready
     * ({@link SharedElements#waitUntilReady()}).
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
     * WHICH WINDOW DID THE ACTION OPEN: a new tab, else another open window with {@code title} (reused), else
     * {@code source} once it shows {@code title} (replaced in the same tab). Checks every 250 ms, up to
     * ui.waits.navigationMs.
     *
     * @throws AssertionError if none shows up in time; the message lists the open windows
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

    /**
     * WHICH PAGE OBJECT BELONGS TO THIS WINDOW: the known one, else its app window's (by title, kept), else the home
     * page for the first window, else a {@link GenericPage}.
     */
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
