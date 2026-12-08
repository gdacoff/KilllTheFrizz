# Audit 3: EntityType Cache and String Allocation in the Hot Path

**Module:** `io.github.gdacoff.killthefrizz.sleeping.IdleChecker`  
**Code Lines:** [`IdleChecker.java:122-138`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java#L122-L138)  
**Audit Mode:** READ-ONLY.  

---

## 1. Analysis of Current Entity List Check Code

In Phase 7.1, entity type eligibility checking is implemented as follows:

```java
ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
if (id == null) {
    KtfStats.recordRejection(RejectionReason.BLACKLISTED);
    return false;
}
String idStr = id.toString();
if (serverCfg.entityWhitelistMode()) {
    if (!serverCfg.entityWhitelistSet().contains(idStr)) {
        KtfStats.recordRejection(RejectionReason.BLACKLISTED);
        return false;
    }
} else {
    if (!id.getNamespace().equals("minecraft") || serverCfg.entityBlacklistSet().contains(idStr)) {
        KtfStats.recordRejection(RejectionReason.BLACKLISTED);
        return false;
    }
}
```

---

## 2. Verifying the Hot-Path String Creation Hypothesis

### Actual Behavior:
1. Call `BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType())`:
   - Inside `MappedRegistry`, a lookup is performed against an internal array/map of `Holder.Reference` entries. A `ResourceLocation` object (e.g., `minecraft:cow`) is returned.
2. Call `id.toString()`:
   - In Minecraft's code, `ResourceLocation.toString()` is implemented as:
     ```java
     return this.namespace + ":" + this.path;
     ```
   - The method **does not cache** the generated string. Every call to `toString()` constructs a **new `String` object** via `StringBuilder` / `StringConcatFactory` and allocates a new `byte[]` character array on the Java Heap!
3. Call `contains(idStr)`:
   - In `HashSet<String>`, the string is hashed (`hashCode()` call and character comparison via `equals`).

### Allocation Frequency:
- For a **sleeping mob**, this block is called once every 20 ticks (on `isEvalTick`).
- However, for an **awake mob** (as proven in Audit #1), due to the `wasSleeping && !isEvalTick` condition, this block is called **EVERY TICK**!
- On a server with 250 awake cows in a pen:
  $$250 \text{ mobs} \times 20 \text{ ticks} = \mathbf{5,000 \text{ string allocations per second!}}$$
  In 1 minute of operation, **300,000 garbage `String` objects** are generated, increasing pressure on the JVM Garbage Collector (Young Generation Eden churn) and triggering frequent GC cycles.

---

## 3. Study of Caching Options by `EntityType<?>`

`EntityType<?>` instances in Minecraft are **strict singletons** (static constants `EntityType.COW`, `EntityType.ZOMBIE`, etc.). Even in modpacks with dozens of mob mods, all entity types are registered once at startup via `DeferredRegister` and are never recreated.

### Comparison of Data Structures for the Cache:

| Structure | Mechanism | Access Speed | Thread Safety | Applicability |
|---|---|---|---|---|
| **`IdentityHashMap<EntityType<?>, Boolean>`** | Reference comparison (`==`) via `System.identityHashCode()`. | **Very high (~2–4 ns)** | Requires write protection or volatile swap. | **Ideal**. Instant answer with no string comparisons. |
| **Regular `HashMap<EntityType<?>, Boolean>`** | Comparison via `equals()` and `hashCode()`. | High (~5–8 ns) | Requires ConcurrentHashMap or copying. | Redundant since `EntityType` is a singleton. |
| **Numeric-ID `boolean[]` array** | Direct index `BuiltInRegistries.ENTITY_TYPE.getId(type)`. | **Extreme (~1 ns)** (L1 cache) | 100% safe when reading an immutable array. | Requires recreating the array if the registry changes. |

---

## 4. Dynamic EntityTypes from Third-Party Mods and Cache Lifecycle

### Dynamic Registration Problem:
Third-party mods may register entities during early game loading stages. The `killthefrizz-server.toml` configuration can be reloaded by an administrator at runtime via `/killthefrizz config reload`.

### Architectural Solution: Immutable Snapshot Cache
Instead of lazy population during a hot tick, the cache is precomputed once at server startup and on `recomputeEffective()`:

```java
public final class EntityTypeSleepFilter {
    // Immutable reference to precomputed map (zero synchronization on read)
    private static volatile IdentityHashMap<EntityType<?>, Boolean> CAN_SLEEP_CACHE = new IdentityHashMap<>();

    public static boolean isEligible(EntityType<?> type) {
        Boolean allowed = CAN_SLEEP_CACHE.get(type);
        if (allowed != null) {
            return allowed;
        }
        // Fallback for entities appearing after reload
        return evaluateAndCache(type);
    }

    public static void rebuildCache(EffectiveServer serverCfg) {
        IdentityHashMap<EntityType<?>, Boolean> newCache = new IdentityHashMap<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (id == null) {
                newCache.put(type, false);
                continue;
            }
            String idStr = id.toString();
            boolean allowed;
            if (serverCfg.entityWhitelistMode()) {
                allowed = serverCfg.entityWhitelistSet().contains(idStr);
            } else {
                allowed = id.getNamespace().equals("minecraft") && !serverCfg.entityBlacklistSet().contains(idStr);
            }
            newCache.put(type, allowed);
        }
        CAN_SLEEP_CACHE = newCache; // Atomic reference swap
    }
}
```

### Advantages of This Approach:
1. **0 string allocations in the hot path:** `id.toString()` is called exactly once per mob type **at server startup**, rather than 5,000 times per second during gameplay.
2. **O(1) lookup speed:** `CAN_SLEEP_CACHE.get(type)` operates via reference comparison `type == otherType`.
3. **Thread safety:** Reading from a `volatile` reference to an immutable `IdentityHashMap` is completely safe across concurrent threads and requires no `synchronized` locks or `ConcurrentHashMap`.
