package com.agenticqa.steps;

import com.agenticqa.pages.Pages;
import com.agenticqa.pages.Window;
import com.agenticqa.pages.shared.WindowNavigator;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.List;
import java.util.Map;

/**
 * Steps that move between the app's windows ({@link WindowNavigator}); after a switch, that window's steps act on
 * it. "I switch to the ... window" looks the window up with {@link Window#of}.
 */
public class WindowSteps {

    private final WindowNavigator windows;
    private final Pages pages;

    /** Pico injects the window navigator and page objects. */
    public WindowSteps(WindowNavigator windows, Pages pages) {
        this.windows = windows;
        this.pages = pages;
    }

    /** Switches to a window by its option text (or "Home"), opening it from the dropdown if needed. */
    @When("I switch to the {string} window")
    public void switchToWindow(String window) {
        windows.switchToWindow(Window.of(window));
    }

    /** Same as "I switch to the ... window", worded for going back to an open window. */
    @When("I go back to the {string} window")
    public void backToWindow(String window) {
        windows.switchToWindow(Window.of(window));
    }

    /** Opens the Price Booking window from the current window's dropdown: {@code When I open the Price Booking window}. */
    @When("I open the Price Booking window")
    public void openPriceBooking() {
        windows.switchToWindow(Window.PRICE_BOOKING);
    }

    /** Opens the Customer window (its option is in the Price Booking dropdown, so open that first). */
    @When("I open the Customer window")
    public void openCustomer() {
        windows.switchToWindow(Window.CUSTOMER_WINDOW);
    }

    /** Opens the Unique window (from the Price Booking dropdown; it replaces Price Booking in that window). */
    @When("I open the Unique window")
    public void openUnique() {
        windows.switchToWindow(Window.UNIQUE_WINDOW);
    }

    /** Selects bookings and days on the Price window from a table: one row per field, its values across. */
    @When("I apply the search on the Price window")
    public void applySearch(Map<String, List<String>> table) {
        pages.price().applySearchs(values(table, "bookings"), values(table, "days"));
    }

    /** The non-empty values of one row of the table, or an empty list if the row is missing. */
    private static List<String> values(Map<String, List<String>> table, String field) {
        return table.getOrDefault(field, List.of()).stream()
                .filter(value -> value != null && !value.isBlank())
                .toList();
    }

    /** Checks the Price window is shown and ready, for example after going back to it. */
    @Then("Verify Price window is displayed")
    public void priceWindowDisplayed() {
        pages.price().verifyDisplayed();
    }

    /** Clicks the filter button of the Price window: {@code When I open the filter on the Price window}. */
    @When("I open the filter on the Price window")
    public void openFilter() {
        pages.price().openFilter();
    }
}
