package com.agenticqa.helpers;

import com.agenticqa.apis.model.Unique;
import com.agenticqa.runner.ScenarioContext;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/** BackUniqueTransit and the context's base uniques, without a browser or a service. */
public class BackUniqueTransitTest {

    @AfterMethod(alwaysRun = true)
    public void clearContext() {
        ScenarioContext.clearAll();   // what TestInitializeHooks.clearScenarioContext does
    }

    @Test
    public void replacesStoredBaseNamesTrimmedAndKeepsOtherValues() {
        ScenarioContext.baseUnique.get().put("U1", new Unique("REG-1001"));
        ScenarioContext.baseUnique.get().put("U2", new Unique("REG-1002"));

        BackUniqueTransit transit = new BackUniqueTransit("10:00", "U1, U2 ,REG-77,");
        assertEquals(transit.getUniqueRegIds(), List.of("REG-1001", "REG-1002", "REG-77"));
        assertEquals(transit.getTime(), "10:00");
    }

    @Test
    public void emptyOrMissingUniqueIdsGiveNoIds() {
        assertTrue(new BackUniqueTransit("10:00", "").getUniqueRegIds().isEmpty());
        assertTrue(new BackUniqueTransit("10:00", null).getUniqueRegIds().isEmpty());
    }

    @Test
    public void baseUniquesKeepOrderAndReplace() {
        Map<String, Unique> map = ScenarioContext.baseUnique.get();
        assertTrue(map.isEmpty());
        map.put("B", new Unique("REG-B"));
        map.put("A", new Unique("REG-A"));
        map.put("B", new Unique("REG-B2"));    // replaces, keeps its position
        assertEquals(List.copyOf(map.keySet()), List.of("B", "A"));
        assertEquals(map.get("B").getUniqRegId(), "REG-B2");
    }

    @Test
    public void parallelScenariosEachSeeOnlyTheirOwnUniques() throws Exception {
        int scenarios = 16;
        ExecutorService pool = Executors.newFixedThreadPool(8);   // fewer threads than scenarios: threads are reused
        try {
            List<Future<List<String>>> results = new ArrayList<>();
            for (int i = 0; i < scenarios; i++) {
                int n = i;
                results.add(pool.submit(() -> {
                    try {
                        ScenarioContext.baseUnique.get().put("U1", new Unique("REG-" + n));   // same name, own value
                        Thread.sleep(5);                             // let the scenarios overlap
                        return new BackUniqueTransit("10:00", "U1").getUniqueRegIds();
                    } finally {
                        ScenarioContext.clearAll();                  // what the @After hook does
                    }
                }));
            }
            for (int i = 0; i < scenarios; i++) {
                assertEquals(results.get(i).get(), List.of("REG-" + i), "scenario " + i + " saw another's unique");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    public void aReusedThreadDoesNotSeeThePreviousScenariosUniques() throws Exception {
        ExecutorService oneThread = Executors.newSingleThreadExecutor();
        try {
            oneThread.submit(() -> {
                ScenarioContext.baseUnique.get().put("U1", new Unique("REG-FIRST"));
                ScenarioContext.clearAll();
            }).get();
            List<String> second = oneThread.submit(() -> new BackUniqueTransit("10:00", "U1").getUniqueRegIds()).get();
            assertEquals(second, List.of("U1"), "the next scenario on the same thread starts empty");
        } finally {
            oneThread.shutdownNow();
        }
    }
}
