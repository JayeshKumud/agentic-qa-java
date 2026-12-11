package com.agenticqa.steps;

import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.Pages;
import com.agenticqa.pages.Window;
import com.agenticqa.pages.shared.WindowNavigator;
import com.microsoft.playwright.Page;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static com.agenticqa.healing.HealingAssertions.assertThat;

/**
 * Steps for the shared buttons ({@link CommonActions}), on the current window; log out goes to the home window first.
 */
public class CommonSteps {

    private final WindowNavigator windows;
    private final Pages pages;

    /** Pico injects the window navigator and the scenario's page objects. */
    public CommonSteps(WindowNavigator windows, Pages pages) {
        this.windows = windows;
        this.pages = pages;
    }

    /** Clicks help in the current window and waits until the help page has loaded; the scenario stays put. */
    @When("I open help")
    public void openHelp() {
        PageComponent current = windows.current();
        CommonActions.openHelp(current.window(), current.healer());
    }

    /**
     * Opens help from the current window (waits for the new page to load) and checks its h1 header, waiting until it
     * shows the text: {@code Then Verify help page opens with header "Help"}. The scenario stays put.
     */
    @Then("Verify help page opens with header {string}")
    public void helpPageOpensWithHeader(String expected) {
        PageComponent current = windows.current();
        Page help = CommonActions.openHelp(current.window(), current.healer());
        assertThat(help.locator("h1").first()).hasText(expected);
    }

    /** Goes to the home window (the only one with log out), logs out and checks the login page. */
    @When("I log out")
    public void logout() {
        HomePage home = windows.switchToWindow(Window.HOME);
        CommonActions.logout(home);
        pages.login().verifyDisplayed();
    }

    /** Clicks the keyboard shortcuts button of the current window: {@code When I open the keyboard shortcuts}. */
    @When("I open the keyboard shortcuts")
    public void openKeyboardShortcuts() {
        PageComponent current = windows.current();
        CommonActions.openKeyboardShortcuts(current.window(), current.healer());
    }
}
