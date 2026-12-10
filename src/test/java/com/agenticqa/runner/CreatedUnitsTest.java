package com.agenticqa.runner;

import com.agenticqa.apis.model.UnitCall;
import com.agenticqa.core.TestSession;
import com.agenticqa.runner.hooks.TestInitializeHooks;
import org.testng.annotations.Test;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/** ScenarioContext.createdUnits: one list per thread, emptied by the clearCreatedUnits hook. */
public class CreatedUnitsTest {

    @Test
    public void eachThreadHasItsOwnUnits() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<List<UnitCall>> first = pool.submit(() -> {
                ScenarioContext.createdUnits.set(List.of(new UnitCall("U-1")));
                Thread.sleep(100);
                return ScenarioContext.createdUnits.get();
            });
            Future<List<UnitCall>> second = pool.submit(() -> {
                ScenarioContext.createdUnits.set(List.of(new UnitCall("U-2"), new UnitCall("U-3")));
                Thread.sleep(100);
                return ScenarioContext.createdUnits.get();
            });
            assertEquals(first.get().size(), 1);
            assertEquals(first.get().get(0).getUnitId(), "U-1");
            assertEquals(second.get().size(), 2);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    public void reusedThreadStartsEmptyAfterTheHook() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();   // one thread, reused like Cucumber's pool
        try {
            TestInitializeHooks hooks = new TestInitializeHooks(new TestSession(), null, null);
            pool.submit(() -> {
                ScenarioContext.createdUnits.get().add(new UnitCall("U-1"));
                hooks.clearCreatedUnits();   // end of scenario
            }).get();
            assertTrue(pool.submit(() -> ScenarioContext.createdUnits.get().isEmpty()).get());
        } finally {
            pool.shutdownNow();
        }
    }
}
