package com.agenticqa.steps;

import lombok.extern.slf4j.Slf4j;
import io.cucumber.java.After;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Deletes what a scenario created after it, pass or fail, newest first:
 * {@code cleanup.add("customer " + id, () -> api.deleteCustomer(id))}. One per scenario (Pico).
 */
@Slf4j
public class ServiceCleanup {
    private final Map<String, Runnable> deletes = new LinkedHashMap<>();

    /** Registers a delete for after the scenario; the same key again replaces it, so a resource is deleted once. */
    public synchronized void add(String key, Runnable delete) {
        deletes.remove(key);
        deletes.put(key, delete);
    }

    /** Unregisters a delete, for a resource the scenario already deleted itself. */
    public synchronized void cancel(String key) {
        deletes.remove(key);
    }

    /**
     * Runs the deletes, newest first. Order 2 (@After: higher runs first): after the evidence and closeBrowser,
     * before teardownData.
     */
    @After(order = 2)
    public synchronized void cleanUp() {
        String[] keys = deletes.keySet().toArray(new String[0]);
        for (int i = keys.length - 1; i >= 0; i--) {
            try {
                deletes.get(keys[i]).run();
                log.info("Cleanup: deleted {}", keys[i]);
            } catch (RuntimeException | AssertionError e) {
                // best effort: cleanup must not hide the real result (API classes fail with Assert.fail)
                log.warn("Cleanup: could not delete {}: {}", keys[i], e.getMessage());
            }
        }
        deletes.clear();
    }
}
