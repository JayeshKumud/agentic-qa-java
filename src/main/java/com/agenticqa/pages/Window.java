package com.agenticqa.pages;

import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.pages.femodule.PricePage;
import com.agenticqa.pages.femodule.UniquePage;
import com.agenticqa.pages.sample.CustomersPage;
import com.agenticqa.pages.shared.WindowNavigator;
import java.util.Arrays;

/**
 * The app's windows. {@link WindowNavigator#switchToWindow(Window)} takes only these values, so a test can never
 * pass an unknown window:
 * <pre>
 * windows.switchToWindow(Window.PRICE_BOOKING);     // opens it from the current window's dropdown
 * windows.switchToWindow(Window.CUSTOMER_WINDOW);   // opens it from the Price Booking window's dropdown
 * windows.switchToWindow(Window.UNIQUE_WINDOW);     // from Price Booking; replaces it in the same window
 * windows.switchToWindow(Window.HOME);              // the scenario's first window
 * </pre>
 * Every window except {@link #HOME} is opened by the dropdown option with its {@link #text()}, and that text is also
 * the new window's title. Adding a window: add a value with its exact option text and its page object.
 */
public enum Window {

    /** The scenario's first window, the home page. Not a dropdown option; it is never opened, only switched to. */
    HOME("Home", HomePage.class),
    /** The Price Booking window: option "Price Booking" of the home page's dropdown. */
    PRICE_BOOKING("Price Booking", PricePage.class),
    /** The Customer window: option "Customer Window" of the Price Booking window's dropdown. */
    CUSTOMER_WINDOW("Customer Window", CustomersPage.class),
    /**
     * The Unique window: option "Unique Window" of the Price Booking window's dropdown. The app loads it into the
     * Price Booking window itself, so that window shows Unique afterwards.
     */
    UNIQUE_WINDOW("Unique Window", UniquePage.class);

    private final String text;
    private final Class<? extends PageComponent> page;

    Window(String text, Class<? extends PageComponent> page) {
        this.text = text;
        this.page = page;
    }

    /** @return the dropdown option's text, exactly as shown, which is also the window's title ("Home" for HOME) */
    public String text() {
        return text;
    }

    /** @return the page object of this window, for example PricePage.class */
    public Class<? extends PageComponent> page() {
        return page;
    }

    /**
     * The window with this exact text, for steps that get it from a feature file: {@code Window.of("Price Booking")}.
     *
     * @param text the option text, or "Home"
     * @return the window
     * @throws IllegalArgumentException if no window has that text (the message lists the known ones)
     */
    public static Window of(String text) {
        return Arrays.stream(values()).filter(w -> w.text.equals(text)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No window '" + text + "'. Known: "
                        + Arrays.stream(values()).map(Window::text).toList() + ". Add it to the Window enum."));
    }

    @Override
    public String toString() {
        return text;
    }
}
