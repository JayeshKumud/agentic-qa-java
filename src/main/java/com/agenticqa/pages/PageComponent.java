package com.agenticqa.pages;

import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.pages.femodule.LoginPage;
import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.pages.shared.SharedElements;
import com.agenticqa.pages.shared.WindowNavigator;
import com.agenticqa.ui.GridLibrary;
import com.agenticqa.core.TestSession;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingLocator;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * A page object that {@link PageComponentFactory} can create. Implementations need a public constructor
 * {@code (Page page, Healer healer)}, which the factory calls, and write their locators in Java on a self-healing
 * page ({@link com.agenticqa.healing.HealingPage}), one method per element, with no locator file:
 * <pre>
 * public class OrdersPage implements PageComponent {
 *     private final Page page;        // its locators heal
 *     private final Page plainPage;   // its locators never heal
 *     private final Healer healer;
 *     public final Locator searchInput;
 *     public final Locator noOrders;      // may rightly be missing
 *
 *     public OrdersPage(Page page, Healer healer) {
 *         this.page = HealingPage.of(page, healer, this);
 *         this.plainPage = HealingPage.plain(page);
 *         this.healer = healer;
 *         this.searchInput = this.page.getByPlaceholder("Search by name");
 *         this.noOrders = this.plainPage.getByText("No orders found");
 *     }
 *
 *     &#64;Override public Page window()     { return plainPage; }
 *     &#64;Override public Healer healer()   { return healer; }
 * }
 * </pre>
 * Actions that are the same on every page, such as {@link #selectDropdownOption}, are written once here as
 * default methods (the help and keyboard shortcuts buttons are in {@link CommonActions}). They run on the page
 * object's own window.
 */
public interface PageComponent {

    /**
     * The browser window (Playwright page) this page object works on, plain (its locators never heal), for
     * anything the page object does not offer: {@code Page window = pages.price().window();}.
     *
     * @return this page object's window
     */
    Page window();

    /** @return the scenario's healer this page object's locators use */
    Healer healer();

    /** @return the title of the browser page */
    default String getTitle() {
        return window().title();
    }

    /**
     * Waits until this page is shown and ready, and fails clearly if it is not. Each page object adds what that
     * means for it (its title, an element only that page has) and ends with {@code shared().waitUntilReady()}; the
     * default only waits until the window is ready ({@link SharedElements#waitUntilReady()}). It is called at the
     * points where a page changes: {@link WindowNavigator} calls it for every window it opens, LoginPage after
     * log out and before sign in, HomePage after sign in.
     *
     * @return this page
     * @throws AssertionError if the page is not shown and ready in time
     */
    default PageComponent verifyDisplayed() {
        shared().waitUntilReady();
        return this;
    }

    /**
     * A locator of this page object by its name, for steps that name an element in the feature
     * ({@code I use the grid in "firstGrid"}): a public method without parameters that returns a Locator, or a
     * Locator field.
     *
     * @param name the method or field name, for example "firstGrid"
     * @return the locator
     * @throws IllegalArgumentException listing the page's locators if there is none with that name
     */
    default Locator locatorNamed(String name) {
        try {
            Method method = getClass().getMethod(name);
            if (Locator.class.isAssignableFrom(method.getReturnType())) return (Locator) method.invoke(this);
        } catch (NoSuchMethodException notAMethod) {
            // try a field
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(getClass().getSimpleName() + "." + name + "() failed: " + e.getCause(), e);
        }
        for (Class<?> type = getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                if (Locator.class.isAssignableFrom(field.getType()) && !Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    return (Locator) field.get(this);
                }
            } catch (NoSuchFieldException notHere) {
                // look in the superclass
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        List<String> names = new ArrayList<>();
        for (Method method : getClass().getMethods()) {
            if (method.getParameterCount() == 0 && Locator.class.isAssignableFrom(method.getReturnType())) {
                names.add(method.getName());
            }
        }
        throw new IllegalArgumentException(getClass().getSimpleName() + " has no locator '" + name
                + "': add a field public final Locator " + name + " (set in the constructor), or use one of: "
                + (names.isEmpty() ? "none" : String.join(", ", names)));
    }

    /**
     * The shared elements (dropdown, help, buttons by their text) in this page object's window:
     * {@code pages.home().shared().textButton("Log Out")}.
     *
     * @return the shared elements of this page's window
     */
    default SharedElements shared() {
        return new SharedElements(window(), healer());
    }

    /**
     * The data grid in this page object's window ({@link GridLibrary}): {@code pricePage.grid().waitUntilLoaded()}.
     * It is the window's only grid, or, if the scenario chose one for this window ({@link TestSession#useGrid}, the
     * step "I use the grid with column ...", or {@link TestSession#useGridIn}, the step "I use the grid in ..."),
     * that grid. With several grids and no choice, use {@link #grid(String)} or {@link #gridIn(String)}.
     *
     * @return the grid of this page's window
     */
    default GridLibrary grid() {
        String container = TestSession.chosenGridContainer(window());
        if (container != null) return gridIn(container);
        String column = TestSession.chosenGridColumn(window());
        return column == null ? new GridLibrary(window(), healer()) : grid(column);
    }

    /**
     * The grid in an element of this page, by the locator's name, for windows with several grids that no column
     * tells apart, and for the step "I use the grid in ...": {@code pricePage.gridIn("firstGrid")}. The element is
     * a locator of this page object ({@link #locatorNamed}): the element around the grid ({@code "#first-grid"}) or
     * the grid element itself ({@code "#first-grid .ag-root-wrapper"}).
     *
     * @param containerName the locator's name, for example "firstGrid"
     * @return the grid in that element
     * @throws IllegalArgumentException if the page object has no locator with that name
     */
    default GridLibrary gridIn(String containerName) {
        return gridIn(locatorNamed(containerName), containerName);
    }

    /**
     * The grid in an element of this page: {@code pricePage.gridIn(pricePage.firstGrid, "firstGrid")}.
     * The element is never healed.
     *
     * @param container the element around the grid, or the grid element itself
     * @param name      the grid's name in messages
     * @return the grid in that element
     */
    default GridLibrary gridIn(Locator container, String name) {
        return new GridLibrary(window(), healer(), HealingLocator.plain(container), name);
    }

    /**
     * The grid of this page object's window that has a column with this header, for windows with several grids:
     * {@code pricePage.grid("Header 1").waitUntilLoaded()}. Pick a column only that grid has.
     *
     * @param column the header text of one of that grid's columns, exactly as shown
     * @return that grid
     */
    default GridLibrary grid(String column) {
        return new GridLibrary(window(), healer(), column);
    }

    /**
     * Opens this window's dropdown and picks one of its options: clicks the dropdown button (one per window, found
     * by its data-testid), then the option (the {@code li} in the option list whose span shows {@code option}). The
     * click on the option waits for the list to appear. If the list closes again before the option is clicked, the
     * button is clicked once more and the option again ({@link SharedElements#dropdownButton},
     * {@link SharedElements#dropdownOption(String)}).
     *
     * @param option the text of the option, exactly as shown, for example {@code Window.PRICE_BOOKING.text()}
     */
    default void selectDropdownOption(String option) {
        try {
            shared().dropdownButton.click();
            shared().dropdownOption(option).click(new Locator.ClickOptions().setTimeout(5000));
        } catch (PlaywrightException listClosedTooSoon) {
            shared().dropdownButton.click();
            shared().dropdownOption(option).click();
        }
    }

    /**
     * Clicks the input of a filter dropdown, found by the label above it ({@code <p class="dropdownV2-label">}),
     * which opens its options ({@link SharedElements#filterDropdownInput(String)}):
     * {@code pricePage.clickFilterDropdown("TEST1")}.
     *
     * @param label the dropdown's label exactly as shown, for example "TEST1" or "TEST2"
     */
    default void clickFilterDropdown(String label) {
        shared().filterDropdownInput(label).click();
    }

    /**
     * The text the filter dropdown's input shows, for example "chose one or more options" before anything is
     * chosen.
     *
     * @param label the dropdown's label exactly as shown
     * @return the input's value
     */
    default String filterDropdownValue(String label) {
        return shared().filterDropdownInput(label).inputValue();
    }
}
