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

/** Buttons that are the same on every page (help, shortcuts, log out) and clear TestNG checks for any window. */
public final class CommonActions {

    private CommonActions() {}

    /** Clicks help, which opens a new page, and returns that page once it has loaded. */
    public static Page openHelp(Page page, Healer healer) {
        Page help = HealingPage.plain(page).waitForPopup(() -> new SharedElements(page, healer).helpButton.click());
        help.waitForLoadState();
        return help;
    }

    /** Clicks the keyboard shortcuts button in the given window. */
    public static void openKeyboardShortcuts(Page page, Healer healer) {
        new SharedElements(page, healer).keyboardShortcutsButton.click();
    }

    /** Logs out from the home page and returns the checked login page. */
    public static LoginPage logout(HomePage home) {
        home.shared().logoutButton.click();
        return new LoginPage(home.window(), home.healer()).verifyDisplayed();
    }

    /** Waits up to ui.waits.assertionMs for an element to be visible, else fails with a TestNG message naming it. */
    public static void assertVisible(Locator element, String what) {
        try {
            element.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE)
                    .setTimeout(Config.getAssertionMs()));
        } catch (PlaywrightException notShown) {
            Assert.fail("Expected " + what + " to be shown within " + Config.getAssertionMs() + " ms, on "
                    + element.page().url());
        }
    }

    /** Waits up to ui.waits.assertionMs for the window title (often set by script), then asserts it. */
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
