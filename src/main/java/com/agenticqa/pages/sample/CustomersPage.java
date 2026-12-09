package com.agenticqa.pages.sample;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import java.util.ArrayList;
import java.util.List;

/**
 * Page object of the customers page ("/"): search form, results table, pagination and the add-customer form.
 * Steps talk to this class and never use selectors themselves.
 * <p>
 * Its locators are written here, one field each (a method for one that takes a value), on a self-healing page ({@link HealingPage}): a changed id is
 * fixed in this class, and the self-healing scenarios rename ids to show a heal. The result rows and the
 * empty-result message can legitimately be absent, so they are on {@code plainPage}, which never heals.
 * <p>
 * Every action that reloads the page (search, add, paging) waits for the new page to finish loading, so the
 * next read never sees the old document.
 */
public class CustomersPage implements PageComponent {

    /** Rows shown per page by the sample app. */
    public static final int PAGE_SIZE = 5;

    /** The browser page title (the tab) of the customers page. */
    public static final String PAGE_TITLE = "Customer Management";

    /** The window; its locators heal. */
    private final Page page;

    /** The same window; its locators never heal. */
    private final Page plainPage;

    private final Healer healer;

    /** The search input. */
    public final Locator searchInput;

    /** The search button. */
    public final Locator searchButton;

    /** The new customer name input. */
    public final Locator newCustomerName;

    /** The new customer email input. */
    public final Locator newCustomerEmail;

    /** The add customer button. */
    public final Locator addCustomerButton;

    /** The next page link. */
    public final Locator nextPageLink;

    /** The previous page link. */
    public final Locator previousPageLink;

    /** The "Page X of Y" text. */
    public final Locator pageIndicator;

    /** Rows of the results table, for assertions such as hasCount; may be none, so never healed. */
    public final Locator rows;

    /** The "No customers found." cell, shown when nothing matches; may rightly be missing, so never healed. */
    public final Locator noResultsMessage;

    /**
     * Wraps the scenario's browser page.
     *
     * @param page   the Playwright page (its context has the UI base URL)
     * @param healer this scenario's healer
     */
    public CustomersPage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
        this.plainPage = HealingPage.plain(page);
        this.healer = healer;
        this.searchInput = this.page.locator("#search-input");
        this.searchButton = this.page.locator("#search-button");
        this.newCustomerName = this.page.locator("#new-customer-name");
        this.newCustomerEmail = this.page.locator("#new-customer-email");
        this.addCustomerButton = this.page.locator("#add-customer-button");
        this.nextPageLink = this.page.locator("#next-page-link");
        this.previousPageLink = this.page.locator("#prev-page-link");
        this.pageIndicator = this.page.locator("#page-indicator");
        this.rows = this.plainPage.locator("#customers-table tr.customer-row");
        this.noResultsMessage = this.plainPage.locator("#no-results");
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
     * Opens the page and checks it is shown ({@link #verifyDisplayed()}).
     *
     * @return this page
     */
    public CustomersPage open() {
        page.navigate("/");
        return verifyDisplayed();
    }

    /**
     * Checks that the customers page is shown and ready: its title, the search box, and the window has finished
     * loading.
     *
     * @return this page
     * @throws AssertionError if it is not shown
     */
    @Override
    public CustomersPage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        CommonActions.assertVisible(searchInput, "the search box of the customers page");
        shared().waitUntilReady();
        return this;
    }

    /**
     * Searches by name (the app matches a case-insensitive part of the name).
     *
     * @param text the text to search for
     * @return this page, showing the results
     */
    public CustomersPage search(String text) {
        searchInput.fill(text);
        clickAndWait(searchButton);
        return this;
    }

    /**
     * Adds a customer through the form. The app redirects back to the unfiltered first page.
     *
     * @param name  the name to type
     * @param email the email to type
     * @return this page, after the redirect
     */
    public CustomersPage addCustomer(String name, String email) {
        newCustomerName.fill(name);
        newCustomerEmail.fill(email);
        clickAndWait(addCustomerButton);
        return this;
    }

    /**
     * Goes to the next page of results.
     *
     * @return this page
     */
    public CustomersPage nextPage() {
        clickAndWait(nextPageLink);
        return this;
    }

    /**
     * Goes to the previous page of results.
     *
     * @return this page
     */
    public CustomersPage previousPage() {
        clickAndWait(previousPageLink);
        return this;
    }

    /**
     * Clicks an element that loads a new page and waits until that page has loaded.
     * The click itself waits for the navigation it starts; waitForLoadState then waits for the new document's
     * load event. This replaces the deprecated {@code page.waitForNavigation(Runnable)}; waitForURL would not
     * work here because adding a customer can redirect back to the same URL.
     *
     * @param element the element to click
     */
    private void clickAndWait(Locator element) {
        element.click();
        page.waitForLoadState();
    }

    /**
     * Reads the rows currently shown.
     *
     * @return one entry per row, top to bottom
     */
    public List<CustomerRow> visibleRows() {
        List<CustomerRow> result = new ArrayList<>();
        for (Locator row : rows.all()) {
            result.add(new CustomerRow(
                    Long.parseLong(row.getAttribute("data-customer-id")),
                    row.locator(".col-name").innerText().trim(),
                    row.locator(".col-email").innerText().trim(),
                    row.locator(".col-status").innerText().trim()));
        }
        return result;
    }

    /**
     * One row of the results table.
     *
     * @param id     the customer id (data-customer-id)
     * @param name   the Name column
     * @param email  the Email column
     * @param status the Status column
     */
    public record CustomerRow(long id, String name, String email, String status) {}
}