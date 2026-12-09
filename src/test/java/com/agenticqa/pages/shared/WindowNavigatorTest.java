package com.agenticqa.pages.shared;

import com.agenticqa.pages.PageComponentFactory;
import com.agenticqa.pages.Pages;
import com.agenticqa.pages.Window;
import com.agenticqa.pages.femodule.HomePage;
import com.agenticqa.pages.femodule.PricePage;
import com.agenticqa.core.TestSession;
import com.microsoft.playwright.Page;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

/**
 * {@link WindowNavigator#open}, {@link WindowNavigator#switchTo}, {@link WindowNavigator#window} and
 * {@link WindowNavigator#makeCurrent} on windows made with setContent: no application needed.
 */
public class WindowNavigatorTest {

    private static final String HOME = """
            <title>Home</title>
            <button id="report" onclick="const w = window.open('about:blank', 'report');
                w.document.write('<title>Report</title><p>Report</p>'); w.document.close();">Report</button>
            <button id="price" onclick="const w = window.open('about:blank');
                w.document.write('<title>Price Booking</title><p>Price</p>'); w.document.close();">Price</button>
            <button id="replace" onclick="document.title = 'Summary'; document.body.innerHTML = '<p>Summary</p>';">
                Summary</button>
            <button id="nothing">Nothing</button>
            """;

    private TestSession session;
    private WindowNavigator windows;
    private Page first;

    @BeforeMethod
    public void openHome() {
        session = new TestSession();
        windows = new WindowNavigator(session, new Pages(session));
        first = session.page();
        first.setContent(HOME);
    }

    @AfterMethod(alwaysRun = true)
    public void closeSession() {
        session.close(false);
    }

    @Test
    public void opensAWindowWithAnyActionAndGoesToIt() {
        assertTrue(windows.current() instanceof HomePage);
        Page report = windows.open(() -> first.click("#report"), "Report");
        assertEquals(report.title(), "Report");
        assertTrue(windows.current() instanceof GenericPage, windows.current().getClass().getName());
        assertSame(windows.current().window(), report);

        // looking at a window does not move the scenario
        assertSame(windows.window("Home"), first);
        assertSame(windows.current().window(), report);

        // by title, back and forth
        assertSame(windows.switchTo("Home"), first);
        assertTrue(windows.current() instanceof HomePage);
        windows.switchTo("Report");
        assertSame(windows.current().window(), report);
    }

    @Test
    public void anAppWindowOpenedByAnyActionGetsItsOwnPageObject() {
        Page price = windows.open(() -> first.click("#price"), "Price Booking");
        assertTrue(windows.current() instanceof PricePage, windows.current().getClass().getName());
        // remembered: switching to it by name does not open it again
        PricePage again = windows.switchToWindow(Window.PRICE_BOOKING);
        assertSame(again.window(), price);
        assertSame(new Pages(session).price(), again);
    }

    @Test
    public void aPageReplacedInTheSameTabIsFoundByItsTitle() {
        Page summary = windows.open(() -> first.click("#replace"), "Summary");
        assertSame(summary, first);
        assertSame(windows.window("Summary"), first);
    }

    @Test
    public void takeScreenshotShowsTheWindowTheScenarioIsOn() {
        session.bindToCurrentThread();
        Page.ScreenshotOptions full = new Page.ScreenshotOptions().setFullPage(true);
        assertEquals(PageComponentFactory.takeScreenshot(), first.screenshot(full), "the home window, full page");
        assertEquals(PageComponentFactory.takeScreenshot(false), first.screenshot(), "the visible part");

        Page report = windows.open(() -> first.click("#report"), "Report");
        byte[] png = PageComponentFactory.takeScreenshot();
        assertEquals(png, report.screenshot(full), "the window opened last");
        assertEquals(java.util.Arrays.copyOf(png, 4), new byte[] {(byte) 0x89, 'P', 'N', 'G'});

        report.close();
        assertEquals(PageComponentFactory.takeScreenshot(), first.screenshot(full), "closed: the first window");
        assertEquals(PageComponentFactory.takeScreenshot(new Pages(session).home()), first.screenshot(full));
    }

    @Test
    public void takeScreenshotNeverOpensABrowser() {
        TestSession apiOnly = new TestSession();
        apiOnly.bindToCurrentThread();
        try {
            IllegalStateException e = expectThrows(IllegalStateException.class, PageComponentFactory::takeScreenshot);
            assertTrue(e.getMessage().contains("has not opened a browser page"), e.getMessage());
            assertTrue(!apiOnly.hasPage());
        } finally {
            apiOnly.close(false);
        }
    }

    @Test
    public void makeCurrentMovesTheScenarioWithoutChecks() {
        windows.open(() -> first.click("#report"), "Report");
        HomePage home = windows.makeCurrent(new Pages(session).home());
        assertSame(windows.current(), home);
    }

    @Test
    public void failsClearlyWhenNoWindowHasTheTitle() {
        AssertionError missing = expectThrows(AssertionError.class, () -> windows.switchTo("Invoice"));
        assertTrue(missing.getMessage().startsWith("No open window has the title 'Invoice'. Open windows: [Home]"),
                missing.getMessage());
        AssertionError notOpened = expectThrows(AssertionError.class,
                () -> windows.open(() -> first.click("#nothing"), "Invoice"));
        assertTrue(notOpened.getMessage().startsWith("Opened 'Invoice' from 'Home', but within"), notOpened.getMessage());
        assertTrue(notOpened.getMessage().contains("no open window has the title 'Invoice'"), notOpened.getMessage());
    }
}
