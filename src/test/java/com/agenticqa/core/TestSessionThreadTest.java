package com.agenticqa.core;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import java.util.concurrent.CompletableFuture;

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

/** TestSession.current() and keep/kept, without a browser. */
public class TestSessionThreadTest {

    private TestSession session;

    @AfterMethod(alwaysRun = true)
    public void closeSession() {
        if (session != null) session.close(false); // no browser was started, so this only unbinds
    }

    @Test
    public void currentReturnsTheBoundSessionUntilItCloses() {
        session = new TestSession();
        session.bindToCurrentThread();
        assertSame(TestSession.current(), session);

        session.close(false);
        expectThrows(IllegalStateException.class, TestSession::current);
    }

    @Test
    public void otherThreadsDoNotSeeTheSession() {
        session = new TestSession();
        session.bindToCurrentThread();
        boolean failedElsewhere = CompletableFuture.supplyAsync(() -> {
            try {
                TestSession.current();
                return false;
            } catch (IllegalStateException expected) {
                return true;
            }
        }).join();
        assertTrue(failedElsewhere, "a session is bound to its own thread only");
    }

    @Test
    public void isBrowserTestOnlyWithABoundSessionThatOpenedAPage() {
        assertFalse(TestSession.isBrowserTest(), "no scenario on this thread: false, not an exception");
        session = new TestSession();
        session.bindToCurrentThread();
        assertFalse(TestSession.isBrowserTest(), "API-only so far: no page was opened");
        assertFalse(session.hasPage(), "isBrowserTest must not open a page");
    }

    @Test
    public void keepsAnObjectByItsTypeForTheScenario() {
        session = new TestSession();
        assertNull(session.kept(StringBuilder.class));
        StringBuilder kept = new StringBuilder("context");
        session.keep(StringBuilder.class, kept);
        assertSame(session.kept(StringBuilder.class), kept);
    }
}
