package com.agenticqa.pages.shared;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Page;

/**
 * The page object of a window without one of its own, for example a report popup the app opened
 * ({@link WindowNavigator#open}, {@link WindowNavigator#switchTo}). It has what every page has: its title, its grid,
 * its dropdown, and {@code verifyDisplayed()}, which waits until the window is ready.
 * <pre>
 * windows.switchTo("Report");
 * windows.current().grid().waitUntilLoaded();
 * </pre>
 */
public class GenericPage implements PageComponent {

    private final Page plainPage;
    private final Healer healer;

    /**
     * Wraps a window.
     *
     * @param page   the window
     * @param healer this scenario's healer
     */
    public GenericPage(Page page, Healer healer) {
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
}
