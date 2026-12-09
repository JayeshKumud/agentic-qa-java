package com.agenticqa.ui;

import com.agenticqa.config.Settings;
import com.agenticqa.ui.healing.Healer;
import com.agenticqa.ui.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.microsoft.playwright.options.WaitUntilState;

/**
 * Page object of the GSN GUI, a separate URL ({@code gui.gsn.url} in the properties files).
 * Its locators are written here, on a self-healing page ({@link HealingPage}).
 */
public class GsnPage implements PageComponents {

    /** The window; its locators heal. */
    private final Page page;

    /** The same window; its locators never heal. */
    private final Page plainPage;

    private final Healer healer;

    /** The user name input of the login form (Keycloak's default id: check it against the real page). */
    public final Locator loginInput;

    /** The password input of the login form. */
    public final Locator passwordInput;

    /** The sign in button of the login form. */
    public final Locator loginButton;

    public GsnPage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
        this.loginInput = this.page.locator("#username");
        this.passwordInput = this.page.locator("#password");
        this.loginButton = this.page.locator("#kc-login");
    }

    @Override
    public Page window() {
        return plainPage;
    }

    @Override
    public Healer healer() {
        return healer;
    }

    /**
     * Opens the GSN GUI: waits for DOMContentLoaded (gui.openTimeoutMs), then until the login input is
     * visible (gui.loginInputTimeoutMs), then until the window is ready ({@link SharedElements#waitUntilReady()}).
     */
    public GsnPage open() {
        page.navigate(Settings.getGsnUrl(), new Page.NavigateOptions()
                .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                .setTimeout(Settings.getGuiOpenTimeoutMs()));
        loginInput.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.VISIBLE)
                .setTimeout(Settings.getLoginInputTimeoutMs()));
        shared().waitUntilReady();
        return this;
    }

    /** Logs in with a user name and password and waits for the next page (DOMContentLoaded). */
    public GsnPage login(String userName, String password) {
        loginInput.fill(userName);
        passwordInput.fill(password);
        loginButton.click();
        page.waitForLoadState(LoadState.DOMCONTENTLOADED,
                new Page.WaitForLoadStateOptions().setTimeout(Settings.getGuiOpenTimeoutMs()));
        return this;
    }
}
