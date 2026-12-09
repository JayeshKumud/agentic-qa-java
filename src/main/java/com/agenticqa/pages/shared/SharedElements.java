package com.agenticqa.pages.shared;

import com.agenticqa.pages.Window;
import com.agenticqa.Config;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.LoadState;
import org.testng.Assert;

/**
 * The elements that are not owned by one page (help button, dropdown, buttons by their text, ...), with one method
 * per element, and {@link #waitUntilReady()}, which every page's verifyDisplayed ends with. The windows the dropdown
 * options open are the {@link Window} enum:
 * <pre>
 * pages.home().shared().logoutButton.click();
 * pages.home().shared().dropdownButton.click();
 * pages.home().shared().roleButton(role).click();
 * new SharedElements(page, healer).helpButton.click();
 * </pre>
 * The locators are written here, on a self-healing page ({@link HealingPage}), so healing and the failure report's
 * element lookups work as for every other element.
 */
public final class SharedElements {

    /** Text of the log out button (home page). */
    public static final String LOG_OUT = "Log Out";

    /**
     * Anything that shows a window is still loading: one selector listing the usual ones. Add the application's own
     * loader here (comma-separated); remove an entry that permanently matches something on a loaded page.
     */
    public static final String LOADING_INDICATORS = "[aria-busy='true'], mat-spinner, mat-progress-spinner, "
            + "mat-progress-bar, .spinner, .loading, .loader, .k-loading-mask, .ngx-spinner-overlay, .blockUI";

    /** True while an element of the selector list given is visible. */
    private static final String NONE_VISIBLE_JS = """
            selector => ![...document.querySelectorAll(selector)].some(e =>
                e.checkVisibility ? e.checkVisibility() : !!(e.offsetWidth || e.offsetHeight || e.getClientRects().length))""";

    /** True once the body shows a visible element. */
    private static final String SOMETHING_SHOWN_JS = """
            () => !!document.body && [...document.body.querySelectorAll('*')].some(e =>
                e.checkVisibility ? e.checkVisibility() : !!(e.offsetWidth || e.offsetHeight || e.getClientRects().length))""";

    /** The window; its locators heal. */
    private final Page page;

    /** The same window; its locators never heal. */
    private final Page plainPage;

    /** The help button (on every page, CommonActions.openHelp). */
    public final Locator helpButton;

    /** The keyboard shortcuts button (on every page, CommonActions.openKeyboardShortcuts). */
    public final Locator keyboardShortcutsButton;

    /** The log out button of the home page: {@code textButton(LOG_OUT)}. */
    public final Locator logoutButton;

    /**
     * The window's dropdown button. Every window has one, found by its data-testid, whatever its text (Add tool,
     * Price Booking, ...).
     */
    public final Locator dropdownButton;

    /** The loading indicators of {@link #LOADING_INDICATORS}, visible or not; never healed. */
    public final Locator loadingIndicators;

    /**
     * Binds the shared elements to a window.
     *
     * @param page   the window to find the elements in
     * @param healer this scenario's healer
     */
    public SharedElements(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.helpButton = this.page.locator("button[aria-label='Help']");
        this.keyboardShortcutsButton = this.page.locator("button[aria-label='Keyboard shortcuts']");
        this.logoutButton = textButton(LOG_OUT);
        this.dropdownButton = this.page.locator("button[data-testid^='dropdown-menu']");
        this.loadingIndicators = this.plainPage.locator(LOADING_INDICATORS);
    }

    /**
     * The role button of the home page, shown after a role is selected: {@code textButton(role)}.
     *
     * @param role the role, for example "COE"
     * @return the button
     */
    public Locator roleButton(String role) {
        return textButton(role);
    }

    /**
     * The {@code button type="button" data-testid="button"} whose {@code div} shows a text, for example "Log Out" or
     * a role such as "COE".
     *
     * @param text the text, exactly as shown
     * @return the button
     */
    public Locator textButton(String text) {
        return page.locator("button[type='button'][data-testid='button']:has(div:text-is('" + quoted(text) + "'))");
    }

    /**
     * An option of the open dropdown, by its text: the li whose span shows it, for example
     * {@code Window.PRICE_BOOKING.text()}.
     *
     * @param option the option's text, exactly as shown
     * @return the option
     */
    public Locator dropdownOption(String option) {
        return page.locator("ul[aria-label='Dropdown Menu'] li:has(span:text-is('" + quoted(option) + "'))");
    }

    /**
     * The input of a filter dropdown, by the label above it, for example "TEST1".
     *
     * @param label the label, exactly as shown
     * @return the input
     */
    public Locator filterDropdownInput(String label) {
        return page.locator(".main-heading_filter_item .dropdownV2-container:has(p.dropdownV2-label:text-is('"
                + quoted(label) + "')) input[data-testid='dropdown-v2-input']");
    }

    /**
     * Waits until the window has loaded, shows something, and no loading indicator ({@link #LOADING_INDICATORS}) is
     * visible, each up to gui.openTimeoutMs. It passes at once on a page that is ready. Call it at the end of a
     * page's verifyDisplayed, after the checks that prove the new page is there (title, an element only it has):
     * right after a click no spinner is visible yet either.
     *
     * @throws AssertionError if the window stays blank or keeps loading
     */
    public void waitUntilReady() {
        waitUntilReady(Config.getGuiOpenTimeoutMs());
    }

    /**
     * {@link #waitUntilReady()} with another timeout.
     *
     * @param timeoutMs per wait, in ms
     * @throws AssertionError if the window stays blank or keeps loading
     */
    public void waitUntilReady(double timeoutMs) {
        try {
            plainPage.waitForLoadState(LoadState.LOAD, new Page.WaitForLoadStateOptions().setTimeout(timeoutMs));
        } catch (PlaywrightException notLoaded) {
            Assert.fail("The window '" + plainPage.url() + "' did not finish loading within " + timeoutMs + " ms");
        }
        try {
            plainPage.waitForFunction(SOMETHING_SHOWN_JS, null,
                    new Page.WaitForFunctionOptions().setTimeout(timeoutMs));
        } catch (PlaywrightException blank) {
            Assert.fail("The window '" + plainPage.url() + "' shows nothing after " + timeoutMs + " ms");
        }
        try {
            plainPage.waitForFunction(NONE_VISIBLE_JS, LOADING_INDICATORS,
                    new Page.WaitForFunctionOptions().setTimeout(timeoutMs));
        } catch (PlaywrightException stillLoading) {
            Assert.fail("The window '" + plainPage.url() + "' has not finished loading after " + timeoutMs
                    + " ms: a loading indicator is still visible (SharedElements.LOADING_INDICATORS)");
        }
    }

    /** A text for a selector between single quotes. */
    private static String quoted(String text) {
        return text.replace("\\", "\\\\").replace("'", "\\'");
    }
}
