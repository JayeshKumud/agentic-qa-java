package com.agenticqa.ui;

import com.agenticqa.ui.healing.Healer;
import com.agenticqa.ui.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * Page object of the home page: the first window after sign in, where other windows are opened from. Steps talk to
 * this class and never use selectors themselves.
 * <p>
 * Its locators are written here, one method each, on a self-healing page ({@link HealingPage}); elements that may
 * rightly be missing are on {@code plainPage}, which never heals.
 */
public class HomePage implements PageComponents {

    /** The browser page title (the tab) of the home page. DUMMY: replace with the real title. */
    public static final String PAGE_TITLE = "Open Platform";

    /** The window; its locators heal. */
    private final Page page;

    /** The same window; its locators never heal. */
    private final Page plainPage;

    private final Healer healer;

    /**
     * Wraps the scenario's browser page.
     *
     * @param page   the Playwright page
     * @param healer this scenario's healer
     */
    public HomePage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, "HomePage");
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
    }

    @Override
    public Page window() {
        return plainPage;
    }

    @Override
    public Healer healer() {
        return healer;
    }

    /** @return the add tool button */
    public Locator addToolButton() {
        return page.locator(".add-tool-button-wrapper");
    }

    /** @return the save layout button */
    public Locator saveLayoutButton() {
        return page.getByText("Save Layout");
    }

    /** @return the load layout button */
    public Locator loadLayoutButton() {
        return page.getByText("Load Layout");
    }

    /** @return the banner shown after a layout is saved; never healed */
    public Locator layoutSavedBanner() {
        return plainPage.getByText("Layout saved");
    }

    /** @return the change role title */
    public Locator roleTitle() {
        return page.getByTestId("change-role");
    }

    /** @return the log out button */
    public Locator logOutButton() {
        return page.getByText("Log out");
    }

    /** @return the open modal dialog; never healed */
    public Locator modalBox() {
        return plainPage.getByTestId("modal-box");
    }

    /** @return the table body rows; never healed */
    public Locator tableRows() {
        return plainPage.locator("tbody tr");
    }

    /** @return the first notification row; never healed */
    public Locator firstNotification() {
        return plainPage.locator("[row-index='0']");
    }

    /**
     * A notifications table cell; never healed.
     *
     * @param column the col-id: severity, time, title or description
     * @param row    0-based row index
     * @return the cell
     */
    public Locator notificationCell(String column, int row) {
        return plainPage.locator("[row-index='" + row + "'] div[col-id='" + column + "']");
    }

    /**
     * The Select button of a role in the change-role dialog: each carries the class {@code role_login_<ROLE>}.
     *
     * @param role the role, for example "COE"
     * @return the button
     */
    public Locator roleLogin(String role) {
        return page.locator("button.button.button-large.button-ghost.role_login_" + role);
    }

    /**
     * The button in the Select column of the row whose Name column is {@code name}.
     *
     * @param name the value in the Name column, for example "COE"
     * @return the button
     */
    public Locator selectButtonByName(String name) {
        return page.locator("button.button-small.button-kkk.role_login_" + name);
    }

    /**
     * Checks that the home page is shown and ready: the browser page title is {@value #PAGE_TITLE}, its dropdown
     * button is visible ({@link SharedElements#dropdownButton()}), and the window has finished loading
     * ({@link SharedElements#waitUntilReady()}). Waits, for example right after sign in.
     *
     * @return this page
     * @throws AssertionError if the home page is not shown
     */
    @Override
    public HomePage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        CommonActions.assertVisible(shared().dropdownButton(), "the home page's dropdown button");
        shared().waitUntilReady();
        return this;
    }

    /**
     * Clicks the Select button of a role ({@link #roleLogin}), waits until the page has loaded, and checks that the
     * page now shows the role's button ({@link SharedElements#roleButton}), so the next step sees the page of the
     * new role.
     *
     * @param role the role as shown in the Role column, for example "COE", "NBE" or "OEM"
     * @return this page
     * @throws AssertionError if the role's button is not shown after the switch
     */
    public HomePage selectRole(String role) {
        clickAndWait(roleLogin(role));
        CommonActions.assertVisible(shared().textButton(role), "the '" + role + "' role button");
        return this;
    }

    /**
     * Clicks the button in the Select column of the row whose Name column (first column) is {@code name}.
     *
     * @param name the value in the Name column, for example "COE"
     * @return this page
     */
    public HomePage selectByName(String name) {
        clickAndWait(selectButtonByName(name));
        return this;
    }

    /**
     * Clicks an element that loads a new page and waits until that page has loaded. The click waits for the
     * navigation it starts; waitForLoadState then waits for the new document's load event.
     *
     * @param element the element to click
     */
    private void clickAndWait(Locator element) {
        element.click();
        page.waitForLoadState();
    }
}
