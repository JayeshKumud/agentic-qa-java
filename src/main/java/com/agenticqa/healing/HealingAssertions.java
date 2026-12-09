package com.agenticqa.healing;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.assertions.PageAssertions;
import com.microsoft.playwright.assertions.PlaywrightAssertions;

/**
 * Playwright's assertThat for page objects' (healing) locators: {@code assertThat(page.searchInput).hasText(...)}.
 * Assert on elements that must be there; may-be-missing ones belong on the plain page.
 */
public final class HealingAssertions {

    private HealingAssertions() {}

    /** Playwright's assertions on a locator, healing or plain. */
    public static LocatorAssertions assertThat(Locator locator) {
        return PlaywrightAssertions.assertThat(HealingLocator.resolved(locator));
    }

    /** Playwright's assertions on a window, healing or plain. */
    public static PageAssertions assertThat(Page page) {
        return PlaywrightAssertions.assertThat(HealingPage.plain(page));
    }
}
