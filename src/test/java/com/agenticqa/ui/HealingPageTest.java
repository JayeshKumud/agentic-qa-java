package com.agenticqa.ui;

import com.agenticqa.ui.healing.ElementDefinition;
import com.agenticqa.ui.healing.FingerprintStore;
import com.agenticqa.ui.healing.HealEvent;
import com.agenticqa.ui.healing.Healer;
import com.agenticqa.ui.healing.HealingLocator;
import com.agenticqa.ui.healing.HealingPage;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.util.List;

import static com.agenticqa.ui.healing.HealingAssertions.assertThat;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotSame;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

/**
 * Locators written in a page object on a {@link HealingPage}: they heal a renamed id, name the element after its
 * method, and work with Playwright's own options and assertions. No application needed.
 */
public class HealingPageTest {

    private static final String FORM = """
            <html><head><title>Search</title></head><body>
              <label for="search-input">Search</label>
              <input id="search-input" placeholder="Search by name" name="q" class="search">
              <button id="search-button" type="button">Search</button>
              <ul><li class="item">One</li><li class="item"><b>Two</b></li></ul>
            </body></html>""";

    private Playwright playwright;
    private Browser browser;
    private Page window;
    private Healer healer;

    /** A page object with its locators in Java. */
    public static final class SearchPage implements PageComponents {
        private final Page page;
        private final Page plainPage;
        private final Healer healer;

        public SearchPage(Page page, Healer healer) {
            this.page = HealingPage.of(page, healer, "SearchPage");
            this.plainPage = HealingPage.plain(page);
            this.healer = healer;
        }

        public Locator searchInput() {
            return page.locator("#search-input");
        }

        public Locator boldItem() {
            return page.locator("li.item").filter(new Locator.FilterOptions().setHas(page.locator("b")));
        }

        public Locator noResults() {
            return plainPage.locator("#no-results");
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

    @BeforeClass
    public void startBrowser() {
        playwright = Playwright.create();
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
    }

    @BeforeMethod
    public void openPage() {
        window = browser.newPage();
        window.setContent(FORM);
        healer = new Healer(FingerprintStore.separate("target/healing/test-fingerprints-" + System.nanoTime() + ".json"));
    }

    @AfterMethod(alwaysRun = true)
    public void closePage() {
        window.close();
    }

    @AfterClass(alwaysRun = true)
    public void stopBrowser() {
        browser.close();
        playwright.close();
    }

    @Test
    public void healsARenamedIdAndNamesTheElementAfterItsMethod() {
        SearchPage search = new SearchPage(window, healer);
        search.searchInput().fill("Ada");                     // baseline fingerprint
        window.setContent(FORM.replace("id=\"search-input\"", "id=\"customer-search\""));

        search.searchInput().fill("Grace");

        assertEquals(window.locator("#customer-search").inputValue(), "Grace");
        List<HealEvent> heals = healer.events();
        assertEquals(heals.size(), 1, heals.toString());
        HealEvent heal = heals.get(0);
        assertEquals(heal.key(), "SearchPage > #search-input");
        assertEquals(heal.description(), "search input");
        assertEquals(heal.newSelector(), "#customer-search");
        assertTrue(heal.file().startsWith("HealingPageTest.java:"), heal.file());
        // the code to put in the page object: the label no longer points at it, its placeholder does
        assertEquals(heal.suggestion(),
                "page.getByPlaceholder(\"Search by name\", new Page.GetByPlaceholderOptions().setExact(true))");
    }

    @Test
    public void suggestsTheRoleAndAccessibleNameOfAHealedButton() {
        Locator button = HealingPage.of(window, healer, "SearchPage").locator("#search-button");
        button.click();
        window.setContent(FORM.replace("id=\"search-button\"", "id=\"find\""));

        button.click();

        HealEvent heal = healer.events().get(0);
        assertEquals(heal.newSelector(), "#find");
        assertEquals(heal.suggestion(),
                "page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(\"Search\").setExact(true))");
    }

    /** A page object with its locators in fields, as the app's pages have them. */
    public static final class FieldsPage implements PageComponents {
        private final Page page;
        private final Healer healer;
        /** The search box. */
        public final Locator searchInput;

        public FieldsPage(Page page, Healer healer) {
            this.page = HealingPage.of(page, healer, this);
            this.healer = healer;
            this.searchInput = this.page.locator("#search-input");
        }

        @Override
        public Page window() {
            return HealingPage.plain(page);
        }

        @Override
        public Healer healer() {
            return healer;
        }
    }

    @Test
    public void aLocatorInAFieldIsNamedAfterTheField() {
        FieldsPage search = new FieldsPage(window, healer);
        search.searchInput.fill("Ada");
        window.setContent(FORM.replace("id=\"search-input\"", "id=\"customer-search\""));

        search.searchInput.fill("Grace");

        HealEvent heal = healer.events().get(0);
        assertEquals(heal.key(), "FieldsPage > #search-input");
        assertEquals(heal.description(), "search input");
        assertEquals(heal.newSelector(), "#customer-search");
        assertTrue(heal.file().startsWith("HealingPageTest.java:"), heal.file());
        assertSame(search.locatorNamed("searchInput"), search.searchInput);
    }

    @Test
    public void countsNeverStartAHeal() {
        SearchPage search = new SearchPage(window, healer);
        search.searchInput().fill("Ada");
        window.setContent(FORM.replace("id=\"search-input\"", "id=\"customer-search\""));

        assertEquals(search.searchInput().count(), 0);
        assertTrue(healer.events().isEmpty(), healer.events().toString());
    }

    @Test
    public void chainedLocatorsAndOptionsWithHealingLocatorsWork() {
        SearchPage search = new SearchPage(window, healer);
        assertEquals(search.boldItem().innerText(), "Two");
        ElementDefinition item = HealingLocator.definitionOf(search.boldItem());
        assertTrue(item.key().startsWith("SearchPage > li.item"), item.key());
        assertEquals(item.description(), "bold item");
    }

    @Test
    public void playwrightAssertionsTakeHealingLocators() {
        SearchPage search = new SearchPage(window, healer);
        assertThat(search.searchInput()).isVisible();
        assertThat(search.noResults()).hasCount(0);
        assertThat(search.window()).hasTitle("Search");
    }

    @Test
    public void thePlainPageAndItsLocatorsNeverHeal() {
        SearchPage search = new SearchPage(window, healer);
        assertSame(search.window(), window);
        Locator plain = search.noResults();
        assertSame(HealingLocator.plain(plain), plain);
        Locator healing = search.searchInput();
        assertNotSame(HealingLocator.plain(healing), healing);
        assertEquals(HealingLocator.definitionOf(plain), null);
    }

    @Test
    public void locatorNamedFindsALocatorMethod() {
        SearchPage search = new SearchPage(window, healer);
        assertEquals(search.locatorNamed("searchInput").getAttribute("name"), "q");
        IllegalArgumentException e = expectThrows(IllegalArgumentException.class, () -> search.locatorNamed("nope"));
        assertTrue(e.getMessage().contains("searchInput"), e.getMessage());
    }

    @Test
    public void waitUntilReadyPassesOnAReadyPage() {
        new SharedElements(window, healer).waitUntilReady(2000);
    }

    @Test
    public void waitUntilReadyFailsWhileASpinnerIsShown() {
        window.setContent("<html><body><p>Orders</p><div class='spinner'>...</div></body></html>");
        AssertionError e = expectThrows(AssertionError.class,
                () -> new SharedElements(window, healer).waitUntilReady(500));
        assertTrue(e.getMessage().contains("loading indicator"), e.getMessage());
    }

    @Test
    public void waitUntilReadyIgnoresHiddenSpinners() {
        window.setContent("<html><body><p>Orders</p><div class='spinner' style='display:none'>...</div></body></html>");
        new SharedElements(window, healer).waitUntilReady(2000);
    }
}
