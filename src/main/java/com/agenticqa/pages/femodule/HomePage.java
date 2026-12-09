package com.agenticqa.pages.femodule;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.pages.shared.SharedElements;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * Page object of the home page, the first window after sign in. Locators are fields on a self-healing page;
 * may-be-missing elements are on {@code plainPage}.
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

    /** Wraps the scenario's browser page. */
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

    /** A notifications table cell (column: severity, time, title or description; 0-based row); never healed. */
    public Locator notificationCell(String column, int row) {
        return plainPage.locator("[row-index='" + row + "'] div[col-id='" + column + "']");
    }

    /** The Select button of a role in the change-role dialog (class {@code role_login_<ROLE>}). */
    public Locator roleLogin(String role) {
        return page.locator("button.button.button-large.button-ghost.role_login_" + role);
    }

    /** The Select button of the row whose Name column is {@code name}. */
    public Locator selectButtonByName(String name) {
        return page.locator("button.button-small.button-kkk.role_login_" + name);
    }

    /** Checks the home page is shown and ready: title {@value #PAGE_TITLE}, the dropdown button, then the window. */
    @Override
    public HomePage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        CommonActions.assertVisible(shared().dropdownButton, "the home page's dropdown button");
        shared().waitUntilReady();
        return this;
    }

    /** Selects a role and checks the page now shows that role's button. */
    public HomePage selectRole(String role) {
        clickAndWait(roleLogin(role));
        CommonActions.assertVisible(shared().textButton(role), "the '" + role + "' role button");
        return this;
    }

    /** Clicks the Select button of the row whose Name column is {@code name}. */
    public HomePage selectByName(String name) {
        clickAndWait(selectButtonByName(name));
        return this;
    }

    /** Clicks an element that loads a new page and waits until that page has loaded. */
    private void clickAndWait(Locator element) {
        element.click();
        page.waitForLoadState();
    }
}
