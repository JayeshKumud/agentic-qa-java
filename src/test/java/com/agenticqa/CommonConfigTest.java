package com.agenticqa;

import com.agenticqa.Config.Mode;
import com.agenticqa.core.BrowserPool;
import org.testng.annotations.Test;

import java.util.List;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

public class CommonConfigTest {

    @Test
    public void environmentFileWinsOverCommon() {
        assertEquals(Config.getEnvironment(), "dev", "environment in common.properties");
        assertEquals(Config.getBaseUrl(), "http://127.0.0.1:8000", "from dev.properties");
        assertFalse(Config.isHeadless(), "dev.properties overrides common.properties");
        assertEquals(Config.getBrowser(), "chromium", "from common.properties");
        assertEquals(Config.getNavigationMs(), 30000);
        assertTrue(Config.getCleanupFolders().contains("target/reports"));
        assertEquals(Config.getVideo(), "failed");
        assertFalse(Config.isIgnoreHttpsErrors());
        assertTrue(Config.isMaximize(), "dev.properties overrides common.properties");
    }

    @Test
    public void readsAnyKeyByName() {
        assertEquals(Config.getJksUsername(), "system");
        assertEquals(Config.getJksPassword(), "system1");
        assertEquals(Config.get("url.feature"), "kl-mmknbj-cd", "from common.properties");
        assertEquals(Config.get("url.klmhh"), "jhshdajh");
        assertEquals(Config.get("cloud"), "testcould");
        assertEquals(Config.get("sct.cllid"), "test", "from dev.properties");
        assertEquals(Config.get("sct.callps"), "tstps");
        assertEquals(Config.get("not.there"), null);
        assertEquals(Config.get("not.there", "fallback"), "fallback");
        expectThrows(IllegalStateException.class, () -> Config.require("not.there"));
    }

    @Test
    public void guiOpenTimeoutComesFromCommonProperties() {
        assertEquals(Config.getGuiOpenTimeoutMs(), 30000);
    }

    @Test
    public void apiUrlIsBuiltFromBaseUrlAndEnvironmentChunk() {
        assertEquals(Config.getApiUrl("customers"), "https://customers-kt-5.test");
    }

    @Test
    public void systemPropertyWins() {
        System.setProperty("sct.cllid", "fromCommandLine");
        try {
            assertEquals(Config.get("sct.cllid"), "fromCommandLine");
        } finally {
            System.clearProperty("sct.cllid");
        }
    }

    @Test
    public void sequentialTagWinsThenParallelThenDefault() {
        assertEquals(Config.modeOf(List.of("@api"), "parallel"), Mode.PARALLEL);
        assertEquals(Config.modeOf(List.of("@api"), "Sequential"), Mode.SEQUENTIAL);
        assertEquals(Config.modeOf(List.of("@Parallel"), "sequential"), Mode.PARALLEL);
        assertEquals(Config.modeOf(List.of("@Sequential"), "parallel"), Mode.SEQUENTIAL);
        assertEquals(Config.modeOf(List.of("@Parallel", "@Sequential"), "parallel"), Mode.SEQUENTIAL);
        assertEquals(Config.modeOf(List.of("@sequential"), "parallel"), Mode.SEQUENTIAL, "case does not matter");
        expectThrows(IllegalArgumentException.class, () -> Config.modeOf(List.of(), "sometimes"));
    }

    @Test
    public void maximizeOnlyAppliesToHeadedRuns() {
        assertTrue(BrowserPool.maximized(true, false));
        assertFalse(BrowserPool.maximized(true, true), "headless keeps the viewport");
    }
}
