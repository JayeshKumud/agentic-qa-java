package com.agenticqa.steps;

import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.Window;
import com.agenticqa.pages.shared.WindowNavigator;
import io.cucumber.java.en.When;

/**
 * Steps for the shared buttons ({@link CommonActions}). Help and keyboard shortcuts act on the window the scenario
 * is on: the home page, or the window the last {@code I switch from ... to the ... window} step opened. Log out is
 * only on the home page, so that step switches to the home window first.
 */
public class CommonSteps {

    private final WindowNavigator windows;

    /**
     * Receives the scenario's window navigator from PicoContainer.
     *
     * @param windows knows which window the scenario is on
     */
    public CommonSteps(WindowNavigator windows) {
        this.windows = windows;
    }

    /**
     * Clicks the help button of the current window and waits until the help page it opens has loaded:
     * {@code When I open help}. The scenario stays on the current window.
     */
    @When("I open help")
    public void openHelp() {
        PageComponent current = windows.current();
        CommonActions.openHelp(current.window(), current.healer());
    }

    /**
     * Switches to the home window, the only one with the log out button, logs out and checks that the login page
     * is shown there (its titles and sign in button): {@code When I log out}.
     */
    @When("I log out")
    public void logout() {
        HomePage home = windows.switchToWindow(Window.HOME);
        CommonActions.logout(home);
    }

    /** Clicks the keyboard shortcuts button of the current window: {@code When I open the keyboard shortcuts}. */
    @When("I open the keyboard shortcuts")
    public void openKeyboardShortcuts() {
        PageComponent current = windows.current();
        CommonActions.openKeyboardShortcuts(current.window(), current.healer());
    }
}
