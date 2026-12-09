package com.agenticqa.pages.shared;

import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.pages.femodule.LoginPage;
import com.agenticqa.Config;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.testng.Assert;

/**
 * Buttons that are the same on every page, clicked in the window passed in, so page objects need no code for
 * them (moving between windows is {@link WindowNavigator}'s job):
 * <pre>
 * Page help = CommonActions.openHelp(session.page(), session.healer());  // opens help in a new page
 * CommonActions.openKeyboardShortcuts(pricePage.page(), session.healer()); // Price window
 * </pre>
 * Their locators live once in {@link SharedElements}. Lookups go through the scenario's healer like every
 * other element, so a button that is not found is listed in the failure report with its selector.
 */
public final class CommonActions {

    private CommonActions() {}

    /**
     * Clicks the help button ({@link SharedElements#helpButton}), which opens help in a new browser page, and
     * waits until that page has loaded.
     *
     * @param page   the window to click it in
     * @param healer this scenario's healer ({@code session.healer()})
     * @return the help page; the window it was opened from stays as it was
     */
    public static Page openHelp(Page page, Healer healer) {
        Page help = HealingPage.plain(page).waitForPopup(() -> new SharedElements(page, healer).helpButton.click());
        help.waitForLoadState();
        return help;
    }

    /**
     * Clicks the keyboard shortcuts button ({@link SharedElements#keyboardShortcutsButton}).
     *
     * @param page   the window to click it in
     * @param healer this scenario's healer ({@code session.healer()})
     */
    public static void openKeyboardShortcuts(Page page, Healer healer) {
        new SharedElements(page, healer).keyboardShortcutsButton.click();
    }

    /**
     * Logs out from the home page, the only page with the log out button: clicks it
     * ({@link SharedElements#logoutButton}), then checks that the login page is shown in the home window
     * ({@link LoginPage#verifyDisplayed()}): {@code CommonActions.logout(pages.home())}.
     *
     * @param home the home page
     * @return the login page, already checked
     * @throws AssertionError if the login page is not shown after log out
     */
    public static LoginPage logout(HomePage home) {
        home.shared().logoutButton.click();
        return new LoginPage(home.window(), home.healer()).verifyDisplayed();
    }

    /**
     * Waits until an element is visible, up to ui.waits.assertionMs, and fails with a clear TestNG message (not a
     * Playwright timeout) if it does not appear: {@code CommonActions.assertVisible(button, "the COE role button")}.
     *
     * @param element the element that must be shown
     * @param what    what it is, for the failure message
     * @throws AssertionError if the element is not visible in time
     */
    public static void assertVisible(Locator element, String what) {
        try {
            element.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE)
                    .setTimeout(Config.getAssertionMs()));
        } catch (PlaywrightException notShown) {
            Assert.fail("Expected " + what + " to be shown within " + Config.getAssertionMs() + " ms, on "
                    + element.page().url());
        }
    }

    /**
     * Checks the browser page title (the text in the tab). Waits up to ui.waits.assertionMs for it, because apps
     * often set the title by script a moment after the page has loaded, then asserts it with TestNG:
     * {@code CommonActions.assertTitle(page, "Price Booking")}.
     *
     * @param page     the window whose title to check
     * @param expected the title, exactly
     * @throws AssertionError if the title is not {@code expected} in time; the message shows the title found
     */
    public static void assertTitle(Page page, String expected) {
        try {
            page.waitForFunction("t => document.title === t", expected,
                    new Page.WaitForFunctionOptions().setTimeout(Config.getAssertionMs()));
        } catch (PlaywrightException otherTitle) {
            // the assert below reports the title found
        }
        Assert.assertEquals(page.title(), expected, "browser page title on " + page.url());
    }
}
