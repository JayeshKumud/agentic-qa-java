package com.agenticqa.pages;

import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.pages.femodule.PricePage;
import com.agenticqa.pages.femodule.UniquePage;
import com.agenticqa.pages.sample.CustomersPage;
import com.agenticqa.pages.shared.WindowNavigator;
import java.util.Arrays;

/**
 * The app's windows, for {@link WindowNavigator#switchToWindow(Window)}. Each but HOME is opened by the dropdown
 * option with its {@link #text()}, which is also its title.
 */
public enum Window {

    /** The scenario's first window, the home page. Not a dropdown option; it is never opened, only switched to. */
    HOME("Home", HomePage.class),
    /** The Price Booking window: option "Price Booking" of the home page's dropdown. */
    PRICE_BOOKING("Price Booking", PricePage.class),
    /** The Customer window: option "Customer Window" of the Price Booking window's dropdown. */
    CUSTOMER_WINDOW("Customer Window", CustomersPage.class),
    /** The Unique window: option "Unique Window" of Price Booking, loaded into the Price Booking window itself. */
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
     * The window with this exact text, for example {@code Window.of("Price Booking")}; fails listing the known ones.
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
