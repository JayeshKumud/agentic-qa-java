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

    /** The login form. */
    public final Locator loginForm;

    /** The username or email field. */
    public final Locator usernameInput;

    /** The password field. */
    public final Locator passwordInput;

    /** The sign in button. */
    public final Locator signInButton;

    /** The invalid username or password error message; may rightly be missing, so never healed. */
    public final Locator invalidLoginError;

    /** Wraps the window that shows the login page. */
    public LoginPage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
        this.loginForm = this.page.locator("#kc-form-login");
        this.usernameInput = this.page.locator("#username");
        this.passwordInput = this.page.locator("#password");
        this.signInButton = this.page.locator("#kc-login");
        this.invalidLoginError = this.plainPage.getByText("Invalid username or password");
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
        CommonActions.assertVisible(signInButton, "the sign in button of the login page");
        shared().waitUntilReady();
        return this;
    }

    /** Waits for the login page, signs in and returns the checked home page. */
    public HomePage signIn(String username, String password) {
        verifyDisplayed(); // waits for the login page (title, sign in button), so no lookup runs mid-redirect
        usernameInput.fill(username);
        passwordInput.fill(password);
        signInButton.click();
        page.waitForLoadState();
        return new HomePage(page, healer).verifyDisplayed();
    }
}
