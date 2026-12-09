package com.agenticqa.ui;

import com.agenticqa.ui.LocatorRepository.Definition;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

/** Locator files: only the grid has one now (page objects write their locators in Java). */
public class LocatorRepositoryTest {

    @Test
    public void readsLocatorsWithTheirFingerprintKey() {
        Definition root = LocatorRepository.get("grid", "root");
        assertEquals(root.key(), "grid.root");
        assertEquals(root.selector(), ".ag-root-wrapper");
        assertEquals(root.description(), "the grid");
        assertFalse(root.heal());
    }

    @Test
    public void skipsComments() {
        assertFalse(LocatorRepository.page("grid").containsKey("_comment"));
    }

    @Test
    public void listsTheLocatorsWhenANameIsUnknown() {
        IllegalArgumentException e = expectThrows(IllegalArgumentException.class,
                () -> LocatorRepository.get("grid", "rot"));
        assertTrue(e.getMessage().contains("root"), e.getMessage());
    }

    @Test
    public void reportsAMissingFile() {
        expectThrows(IllegalArgumentException.class, () -> LocatorRepository.page("no-such-page"));
    }
}
