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
 * A page object: a public {@code (Page, Healer)} constructor, and its locators as fields on a self-healing page
 * ({@code this.page = HealingPage.of(page, healer, this)}). Actions common to every page are default methods here.
 */
public interface PageComponent {

    /** This page object's window, plain (its locators never heal), for anything the page object does not offer. */
    Page window();

    /** @return the scenario's healer this page object's locators use */
    Healer healer();

    /** @return the title of the browser page */
    default String getTitle() {
        return window().title();
    }

    /**
     * Waits until this page is shown and ready, else fails; page objects add their own checks and end with
     * {@code shared().waitUntilReady()}, which is all the default does.
     */
    default PageComponent verifyDisplayed() {
        shared().waitUntilReady();
        return this;
    }

    /**
     * A locator of this page object by its field or method name (for steps naming an element); fails listing the names.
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
     * The scenario's page objects, as steps get them: {@code pages().home()} is the same object as {@code pages.home()}.
     * Works only while a scenario runs. A page of another window ({@code pages().price()}) must be opened with
     * WindowNavigator first, else it is created on the first window.
     */
    default Pages pages() {
        return new Pages(TestSession.current());
    }

    /** The shared elements (dropdown, help, text buttons) of this page's window. */
    default SharedElements shared() {
        return new SharedElements(window(), healer());
    }

    /**
     * The grid of this page's window: its only grid, or the one the scenario picked ("I use the grid with column ..."
     * or "... in ..."). With several grids and no pick, use {@link #grid(String)} or {@link #gridIn(String)}.
     */
    default GridLibrary grid() {
        String container = TestSession.chosenGridContainer(window());
        if (container != null) return gridIn(container);
        String column = TestSession.chosenGridColumn(window());
        return column == null ? new GridLibrary(window(), healer()) : grid(column);
    }

    /** The grid inside a locator of this page, by the locator's name: {@code pricePage.gridIn("firstGrid")}. */
    default GridLibrary gridIn(String containerName) {
        return gridIn(locatorNamed(containerName), containerName);
    }

    /** The grid inside an element of this page, never healed; {@code name} is used in messages. */
    default GridLibrary gridIn(Locator container, String name) {
        return new GridLibrary(window(), healer(), HealingLocator.plain(container), name);
    }

    /** The grid of this window with a column with this header: {@code pricePage.grid("Header 1")}. */
    default GridLibrary grid(String column) {
        return new GridLibrary(window(), healer(), column);
    }

    /** Opens this window's dropdown and clicks an option (reopening the list once if it closed). */
    default void selectDropdownOption(String option) {
        try {
            shared().dropdownButton.click();
            shared().dropdownOption(option).click(new Locator.ClickOptions().setTimeout(5000));
        } catch (PlaywrightException listClosedTooSoon) {
            shared().dropdownButton.click();
            shared().dropdownOption(option).click();
        }
    }

    /** Clicks the input of a filter dropdown, by the label above it, which opens its options. */
    default void clickFilterDropdown(String label) {
        shared().filterDropdownInput(label).click();
    }

    /** The text the filter dropdown's input shows, for example "chose one or more options". */
    default String filterDropdownValue(String label) {
        return shared().filterDropdownInput(label).inputValue();
    }
}
