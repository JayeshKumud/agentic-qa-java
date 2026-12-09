# Sharing data between steps: `ScenarioContext`

The data the steps of one scenario share is in
[`ScenarioContext`](../src/test/java/com/agenticqa/context/ScenarioContext.java): one field per value, with a
getter and a setter. One step sets a value, a later step in any step class reads it.

```java
public class CustomerApiSteps {
    private final ScenarioContext context;

    public CustomerApiSteps(ScenarioContext context, ServiceCleanup cleanup) {   // PicoContainer passes it in
        this.context = context;
        ...
    }

    @Given("a customer named {string} exists")
    public void createCustomer(String name) {
        ...
        context.setLastResponse(response);
        context.setCustomer(customer);
    }
}

// CustomerUiSteps, a later step
pages.customers().open().search(context.getCustomer().getName());
```

## Two classes, two jobs

| Class | Holds | Used by |
|---|---|---|
| `ScenarioContext` | **your test data**: the customer, the last API response, the uniques created, the zone id ... | steps, hooks, helpers |
| [`TestSession`](../src/main/java/com/agenticqa/core/TestSession.java) | **the framework's state**: the browser page, the healer, the page objects, the grid picked per window | the framework (`Pages`, `WindowNavigator`, hooks); a step only for `session.page()` |

Most step classes ask only for `ScenarioContext` and `Pages`.

## One per scenario, nothing to clear

PicoContainer creates a new `ScenarioContext` when a scenario starts and gives the same instance to every step class
and hook that asks for it in its constructor. The next scenario gets a new one, so:

- **parallel scenarios never see each other's data:** each has its own instance; there are no `static` fields and no
  `ThreadLocal`s;
- **there is no `clear()`:** a value cannot leak into the next scenario, because the next scenario has a new context.

## The values

| Getter / setter | Type | Set by | Read by |
|---|---|---|---|
| `getCustomer` / `setCustomer` | `Customer` | API steps (created or updated customer), "I add a customer ... through the form" | API checks, GUI search and row comparison |
| `getLastResponse` / `setLastResponse` | REST Assured `Response` | every API step | `Then the API responds with status ...`, `DebugInformationCollector` |
| `getNameTag` / `setNameTag` | `String` | `Given {int} customers share a unique name tag` | GUI search for the tag |
| `getBaseDataPath`, `getScenarioPath` | `String` | `TestDataSetup.putTestDataPaths` | steps that read test data files |
| `getZoneId` / `setZoneId` | `Long` (null if none) | `Given a unique zone id is set` | zone steps; `teardownData` deletes the zone |
| `getViews` / `setViews` | `List<String>` (a copy) | your steps | your steps |
| `getCreatedUnique` / `addCreatedUnique` | `List<Unique>`, oldest first | steps that create a unique | later steps |
| `getBaseUnique` / `putBaseUnique(name, unique)` | `Map<String, Unique>`, in put order | `UniqueSteps` | `BackUniqueTransit` |
| `getMqMessage`, `getMqMessages` | `MqMessage`, `List<MqMessage>` | `MqSteps` | `MqSteps` |

A getter returns null (or an empty list or map) when no step set the value. Check it where a value is optional:
`if (context.getZoneId() != null)`.

## Adding a value

Add a private field and its getter and setter: an `add...` method for a list, a `put...` method for a map.

```java
/** The order the scenario placed. */
private Order order;

public Order getOrder() { return order; }
public void setOrder(Order order) { this.order = order; }
```

## From code that PicoContainer does not create

A static helper or a collector has no constructor PicoContainer calls. It uses `ScenarioContext.current()`, the
context of the scenario running on this thread (the same instance the steps have):

```java
Map<String, Unique> baseUniques = ScenarioContext.current().getBaseUnique();   // BackUniqueTransit
```

It works because the context registers itself in the scenario's `TestSession` when PicoContainer creates it, and
`TestInitializeHooks` asks for it, so it exists from the first hook on. `current()` fails with a clear message
outside a scenario and on another thread (`CompletableFuture`, parallel streams).

## What not to do

- **No `static` fields for scenario data:** every scenario, parallel ones too, would share them.
- **No `new ScenarioContext(...)` in steps:** that is a separate, empty object. Receive it in the constructor.
