package com.agenticqa.steps;

import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.Window;
import com.agenticqa.pages.shared.WindowNavigator;
import io.cucumber.java.en.When;

/**
 * Steps for the shared buttons ({@link CommonActions}), on the current window; log out goes to the home window first.
 */
public class CommonSteps {

    private final WindowNavigator windows;

    /** Pico injects the window navigator. */
    public CommonSteps(WindowNavigator windows) {
        this.windows = windows;
    }

    /** Clicks help in the current window and waits until the help page has loaded; the scenario stays put. */
    @When("I open help")
    public void openHelp() {
        PageComponent current = windows.current();
        CommonActions.openHelp(current.window(), current.healer());
    }

    /** Goes to the home window (the only one with log out), logs out and checks the login page. */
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
