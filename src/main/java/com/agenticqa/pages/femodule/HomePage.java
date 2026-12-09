package com.agenticqa.pages.femodule;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.pages.shared.SharedElements;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * Page object of the home page: the first window after sign in, where other windows are opened from. Steps talk to
 * this class and never use selectors themselves.
 * <p>
 * Its locators are written here, one field each (a method for one that takes a value), on a self-healing page ({@link HealingPage}); elements that may
 * rightly be missing are on {@code plainPage}, which never heals.
 */
public class HomePage implements PageComponent {

    /** The browser page title (the tab) of the home page. DUMMY: replace with the real title. */
    public static final String PAGE_TITLE = "Open Platform";

    /** The window; its locators heal. */
    private final Page page;

    /** The same window; its locators never heal. */
    private final Page plainPage;

    private final Healer healer;

    /** The add tool button. */
    public final Locator addToolButton;

    /** The save layout button. */
    public final Locator saveLayoutButton;

    /** The load layout button. */
    public final Locator loadLayoutButton;

    /** The banner shown after a layout is saved; never healed. */
    public final Locator layoutSavedBanner;

    /** The change role title. */
    public final Locator roleTitle;

    /** The log out button. */
    public final Locator logOutButton;

    /** The open modal dialog; never healed. */
    public final Locator modalBox;

    /** The table body rows; never healed. */
    public final Locator tableRows;

    /** The first notification row; never healed. */
    public final Locator firstNotification;

    /**
     * Wraps the scenario's browser page.
     *
     * @param page   the Playwright page
     * @param healer this scenario's healer
     */
    public HomePage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
        this.addToolButton = this.page.locator(".add-tool-button-wrapper");
        this.saveLayoutButton = this.page.getByText("Save Layout");
        this.loadLayoutButton = this.page.getByText("Load Layout");
        this.layoutSavedBanner = this.plainPage.getByText("Layout saved");
        this.roleTitle = this.page.getByTestId("change-role");
        this.logOutButton = this.page.getByText("Log out");
        this.modalBox = this.plainPage.getByTestId("modal-box");
        this.tableRows = this.plainPage.locator("tbody tr");
        this.firstNotification = this.plainPage.locator("[row-index='0']");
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
     * button is visible ({@link SharedElements#dropdownButton}), and the window has finished loading
     * ({@link SharedElements#waitUntilReady()}). Waits, for example right after sign in.
     *
     * @return this page
     * @throws AssertionError if the home page is not shown
     */
    @Override
    public HomePage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        CommonActions.assertVisible(shared().dropdownButton, "the home page's dropdown button");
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
