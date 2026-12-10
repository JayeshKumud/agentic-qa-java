package com.agenticqa.pages.femodule;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/** Page object of the login page, shown after log out and before sign in. */
public class LoginPage implements PageComponent {

    /** The browser page title (the tab) of the login page. DUMMY: replace with the real title. */
    public static final String PAGE_TITLE = "Sign in to Open Platform";

    /** The window; its locators heal. */
    private final Page page;

    /** The same window; its locators never heal. */
    private final Page plainPage;

    private final Healer healer;

    /** Wraps the window that shows the login page. */
    public LoginPage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
    }

    /** The login form. */
    public Locator loginForm() {
        return page.locator("#kc-form-login");
    }

    /** The username or email field. */
    public Locator usernameInput() {
        return page.locator("#username");
    }

    /** The password field. */
    public Locator passwordInput() {
        return page.locator("#password");
    }

    /** The sign in button. */
    public Locator signInButton() {
        return page.locator("#kc-login");
    }

    /** The login option of a role: {@code roleLogin("admin")} finds class "role_lgin_admin". Built with {@code +}. */
    public Locator roleLogin(String role) {
        return page.locator("[class*='role_lgin_" + role + "']");
    }

    /**
     * The login option of a type: {@code typeLogin("user")} finds class "type_lgin_user". Built with
     * {@code String.format}. DUMMY class prefix: replace with the real one.
     */
    public Locator typeLogin(String type) {
        return page.locator(String.format("[class*='type_lgin_%s']", type));
    }

    /**
     * The login option of an office: {@code officeLogin("london")} finds class "office_lgin_london". Built with
     * {@code formatted}. DUMMY class prefix: replace with the real one.
     */
    public Locator officeLogin(String office) {
        return page.locator("[class*='office_lgin_%s']".formatted(office));
    }

    /** The invalid username or password error message; may rightly be missing, so never healed. */
    public Locator invalidLoginError() {
        return plainPage.getByText("Invalid username or password");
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
     * Checks the login page is shown: title {@value #PAGE_TITLE} and the sign in button, then the window is ready.
     */
    @Override
    public LoginPage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        CommonActions.assertVisible(signInButton(), "the sign in button of the login page");
        shared().waitUntilReady();
        return this;
    }

    /** Waits for the login page, signs in and returns the checked home page. */
    public HomePage signIn(String username, String password) {
        verifyDisplayed(); // waits for the login page (title, sign in button), so no lookup runs mid-redirect
        usernameInput().fill(username);
        passwordInput().fill(password);
        signInButton().click();
        page.waitForLoadState();
        return new HomePage(page, healer).verifyDisplayed();
    }
}
