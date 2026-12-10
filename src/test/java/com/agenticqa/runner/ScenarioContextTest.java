package com.agenticqa.runner;

import com.agenticqa.apis.model.UnitCall;
import com.agenticqa.core.TestSession;
import com.agenticqa.runner.hooks.TestInitializeHooks;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotSame;
import static org.testng.Assert.assertTrue;

/** ScenarioContext's static ThreadLocals: one value per thread, all emptied by clearAll after a scenario. */
public class ScenarioContextTest {

    @AfterMethod(alwaysRun = true)
    public void clearContext() {
        ScenarioContext.clearAll();
    }

    @Test
    public void eachThreadHasItsOwnValues() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<List<UnitCall>> first = pool.submit(() -> {
                ScenarioContext.createdUnits.set(List.of(new UnitCall("U-1")));
                ScenarioContext.zoneId.set(1L);
                Thread.sleep(100);
                assertEquals(ScenarioContext.zoneId.get(), Long.valueOf(1L));
                return ScenarioContext.createdUnits.get();
            });
            Future<List<UnitCall>> second = pool.submit(() -> {
                ScenarioContext.createdUnits.set(List.of(new UnitCall("U-2"), new UnitCall("U-3")));
                ScenarioContext.zoneId.set(2L);
                Thread.sleep(100);
                assertEquals(ScenarioContext.zoneId.get(), Long.valueOf(2L));
                return ScenarioContext.createdUnits.get();
            });
            assertEquals(first.get().size(), 1);
            assertEquals(first.get().get(0).getUnitId(), "U-1");
            assertEquals(second.get().size(), 2);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Fails when a field is added to ScenarioContext but not to clearAll. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void clearAllEmptiesEveryField() throws Exception {
        Object marker = new Object();
        List<Field> fields = threadLocalFields();
        for (Field field : fields) {
            ((ThreadLocal) field.get(null)).set(marker);
        }
        ScenarioContext.clearAll();
        for (Field field : fields) {
            assertNotSame(((ThreadLocal<?>) field.get(null)).get(), marker, field.getName() + " is not in clearAll()");
        }
    }

    @Test
    public void reusedThreadStartsEmptyAfterTheHook() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();   // one thread, reused like Cucumber's pool
        try {
            TestInitializeHooks hooks = new TestInitializeHooks(new TestSession(), null);
            pool.submit(() -> {
                ScenarioContext.createdUnits.get().add(new UnitCall("U-1"));
                ScenarioContext.nameTag.set("Batch 1");
                hooks.clearScenarioContext();   // end of scenario
            }).get();
            assertTrue(pool.submit(() -> ScenarioContext.createdUnits.get().isEmpty()
                    && ScenarioContext.nameTag.get() == null).get());
        } finally {
            pool.shutdownNow();
        }
    }

    private static List<Field> threadLocalFields() {
        List<Field> fields = List.of(ScenarioContext.class.getDeclaredFields()).stream()
                .filter(f -> Modifier.isStatic(f.getModifiers()) && f.getType() == ThreadLocal.class)
                .toList();
        assertTrue(fields.size() > 10, "found " + fields.size() + " ThreadLocal fields");
        return fields;
    }
}
