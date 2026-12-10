# Sharing data between steps: `ScenarioContext`

The data the steps of one scenario share is in
[`ScenarioContext`](../src/test/java/com/agenticqa/runner/ScenarioContext.java): one `public static final
ThreadLocal` per value. One step sets a value, a later step in any class reads it. Nothing is passed in a
constructor: every class uses `ScenarioContext.` directly.

```java
// CustomerApiSteps
@Given("a customer named {string} exists")
public void createCustomer(String name) {
    ...
    ScenarioContext.lastResponse.set(response);
    ScenarioContext.customer.set(customer);
}

// CustomerUiSteps, a later step
pages.customers().open().search(ScenarioContext.customer.get().getName());
```

## Two classes, two jobs

| Class | Holds | Used by |
|---|---|---|
| `ScenarioContext` | **your test data**: the customer, the last API response, the uniques created, the zone id ... | steps, hooks, helpers |
| [`TestSession`](../src/main/java/com/agenticqa/core/TestSession.java) | **the framework's state**: the browser page, the healer, the page objects, the grid picked per window | the framework (`Pages`, `WindowNavigator`, hooks); a step only for `session.page()` |

## One value per thread, cleared after each scenario

Cucumber runs each scenario, with its hooks, from start to end on one thread. Each `ThreadLocal` holds a separate
value per thread, so:

- **parallel scenarios never see each other's data:** they run on different threads;
- **the hook `TestInitializeHooks.clearScenarioContext` (`@After`, order 0) calls `ScenarioContext.clearAll()`:**
  threads are pooled and run the next scenario, which must start empty. Order 0 runs last, so every other `@After`
  hook (for example `teardownData`, which reads `zoneId`) still sees the values.

## The values

| Field | Type | Set by | Read by |
|---|---|---|---|
| `customer` | `Customer` | API steps (created or updated customer), "I add a customer ... through the form" | API checks, GUI search and row comparison |
| `lastResponse` | REST Assured `Response` | every API step | `Then Verify API responds with status ...`, `DebugInformationCollector` |
| `nameTag` | `String` | `Given {int} customers share a unique name tag` | GUI search for the tag |
| `baseDataPath`, `scenarioPath` | `String` | `TestDataSetup.putTestDataPaths` | steps that read test data files |
| `zoneId` | `Long` (null if none) | `Given a unique zone id is set` | zone steps; `teardownData` deletes the zone |
| `views` | `List<String>` | your steps | your steps |
| `createdUnique` | `List<Unique>`, oldest first | steps that create a unique | later steps |
| `baseUnique` | `Map<String, Unique>`, in put order | `UniqueSteps` | `BackUniqueTransit` |
| `createdUnits` | `List<UnitCall>` | your steps | your steps |
| `mqMessage`, `mqMessages` | `MqMessage`, `List<MqMessage>` | `MqSteps` | `MqSteps` |

Use them as `ScenarioContext.zoneId.set(id)` and `ScenarioContext.zoneId.get()`. A list or map starts empty, so add
to it with `ScenarioContext.baseUnique.get().put(name, unique)`. Any other value is null when no step set it, so
check it where it is optional: `if (ScenarioContext.zoneId.get() != null)`.

## Adding a value

1. Add the field. A list or map gets `withInitial`, so it is never null:

   ```java
   /** The item the scenario added. */
   public static final ThreadLocal<Item> item = new ThreadLocal<>();

   /** The items the scenario added. */
   public static final ThreadLocal<List<Item>> items = ThreadLocal.withInitial(ArrayList::new);
   ```

2. Add `item.remove();` to `clearAll()`. If you forget, `ScenarioContextTest.clearAllEmptiesEveryField` fails.

## What not to do

- **No plain `static` fields** (without `ThreadLocal`) for scenario data: every scenario, parallel ones too, would
  share them.
- **No `context.` and no constructor parameter:** the fields are static, so write `ScenarioContext.customer.get()`.
- **Not from another thread:** code in an executor, `CompletableFuture` or a parallel stream runs on another thread
  and sees empty values. Read the value in the step first and pass it in.
