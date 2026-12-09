package com.agenticqa;

import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

public class ConfigTest {

    private static final Map<String, String> VARS = Map.of("UAT_URL", "https://uat.example", "EMPTY", "");

    @Test
    public void fillsPlaceholdersAndFallbacks() {
        assertEquals(Config.fill("${UAT_URL}/app", VARS::get), "https://uat.example/app");
        assertEquals(Config.fill("${MISSING:-http://localhost:8000}", VARS::get), "http://localhost:8000");
        assertEquals(Config.fill("${UAT_URL:-unused}", VARS::get), "https://uat.example");
        assertEquals(Config.fill("key=${EMPTY}", VARS::get), "key=");
        assertEquals(Config.fill("no placeholders", VARS::get), "no placeholders");
    }

    @Test
    public void failsOnAPlaceholderWithoutValue() {
        IllegalStateException e = expectThrows(IllegalStateException.class,
                () -> Config.fill("${API_KEY}", VARS::get));
        assertTrue(e.getMessage().contains("API_KEY"), e.getMessage());
    }

    @Test
    public void environmentNameLosesSurroundingQuotes() {
        assertEquals(Config.unquote("\"dev\""), "dev");
        assertEquals(Config.unquote(" 'uat' "), "uat");
        assertEquals(Config.unquote("dev"), "dev");
        assertEquals(Config.unquote(null), "");
    }

    @Test
    public void retryAppliesByTagExpression() {
        String tags = "@ui and not @noretry";
        assertTrue(Config.retryAppliesTo(List.of("@ui", "@smoke"), 2, tags));
        assertFalse(Config.retryAppliesTo(List.of("@ui", "@noretry"), 2, tags));
        assertFalse(Config.retryAppliesTo(List.of("@api"), 2, tags));
        assertTrue(Config.retryAppliesTo(List.of(), 1, ""));
        assertFalse(Config.retryAppliesTo(List.of("@ui"), 0, ""));
    }
}
