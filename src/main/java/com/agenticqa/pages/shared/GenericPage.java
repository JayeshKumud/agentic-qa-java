package com.agenticqa.pages.shared;

import com.agenticqa.pages.PageComponent;
import com.agenticqa.healing.Healer;
import com.agenticqa.healing.HealingPage;
import com.microsoft.playwright.Page;

/**
 * The page object of a window without its own, for example a report popup: title, grid, dropdown, verifyDisplayed.
 */
public class GenericPage implements PageComponent {

    private final Page plainPage;
    private final Healer healer;

    /** Wraps a window. */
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
