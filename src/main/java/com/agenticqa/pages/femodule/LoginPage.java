package com.agenticqa.pages.femodule;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * Page object of the login page, shown after log out ({@link CommonActions#logout}) and before sign in.
 * Steps talk to this class and never use selectors themselves.
 * <p>
 * Its locators are written here, on a self-healing page ({@link HealingPage}).
 */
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

    /**
     * Wraps the window that shows the login page.
     *
     * @param page   the Playwright page
     * @param healer this scenario's healer
     */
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
     * Checks that the login page is shown: the browser page title is {@value #PAGE_TITLE} and the sign in button
     * is visible, then waits until the window is ready. Waits for the page to appear, for example right after log
     * out.
     *
     * @return this page
     * @throws AssertionError if the title or the sign in button is not shown
     */
    @Override
    public LoginPage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        CommonActions.assertVisible(signInButton, "the sign in button of the login page");
        shared().waitUntilReady();
        return this;
    }

    /**
     * Signs in and checks that the home page is shown. It first waits for the login page ({@link #verifyDisplayed()}),
     * so the form is not looked up while a redirect to the login page is still running.
     *
     * @param username the user name or email
     * @param password the password
     * @return the home page, already checked with {@link HomePage#verifyDisplayed()}
     * @throws AssertionError if the login page is not shown, or the home page is not shown after sign in
     */
    public HomePage signIn(String username, String password) {
        verifyDisplayed(); // waits for the login page (title, sign in button), so no lookup runs mid-redirect
        usernameInput.fill(username);
        passwordInput.fill(password);
        signInButton.click();
        page.waitForLoadState();
        return new HomePage(page, healer).verifyDisplayed();
    }
}
