package com.agenticqa.pages.femodule;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.pages.Window;
import com.agenticqa.pages.shared.CommonActions;
import com.agenticqa.pages.shared.WindowNavigator;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Page;

/**
 * The Unique window: option "Unique Window" of the Price Booking window's dropdown. The app loads it into the Price
 * Booking window itself (no new browser window); {@link WindowNavigator} handles that. Open it with
 * {@code windows.switchToWindow(Window.UNIQUE_WINDOW)}, then use {@code pages.unique()}.
 * <p>
 * Its locators are written here, on a self-healing page ({@link HealingPage}).
 */
public class UniquePage implements PageComponent {

    /** The window's title, which is also its dropdown option. */
    public static final String PAGE_TITLE = Window.UNIQUE_WINDOW.text();

    /** The window; its locators heal. */
    private final Page page;

    /** The same window; its locators never heal. */
    private final Page plainPage;

    private final Healer healer;

    /**
     * Wraps the Unique window.
     *
     * @param page   the window the Unique page is shown in
     * @param healer this scenario's healer
     */
    public UniquePage(Page page, Healer healer) {
        this.page = HealingPage.of(page, healer, this);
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

    /**
     * Waits until the Unique window is shown and ready: checks its title, then waits until the window has finished
     * loading. Add a check of an element only this window has, before the wait, once it has a locator here.
     *
     * @return this page
     */
    @Override
    public UniquePage verifyDisplayed() {
        CommonActions.assertTitle(page, PAGE_TITLE);
        shared().waitUntilReady();
        return this;
    }
}
