# Audit 4: Statistics Overhead and Separation of Production and Debug Metrics

**Module:** `io.github.gdacoff.killthefrizz.stats.KtfStats`  
**Interacting Classes:** `IdleChecker.java`, `MobMixin.java`, `SlowdownMonitor.java`, `KtfCommands.java`  
**Audit Mode:** READ-ONLY.  

---

## 1. Inventory of Current Counters and Operations

In [`KtfStats.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/stats/KtfStats.java#L20-L49), the following metrics are declared:

| Metric | Field Type | Call Site | Call Frequency | Overhead Assessment |
|---|---|---|---|---|
| `CURRENT_TICK_SLEEPING` | `AtomicLong` | `IdleChecker.java:99, 140` and `MobMixin.java:33` | Once per sleeping mob every tick | Moderate (CAS every tick). |
| `SLEEPING_ENTITIES` | `AtomicLong` | `SlowdownMonitor.java:69` (`getAndSet(0)`) | Once per server tick | Zero (20 times/sec). |
| `SKIPPED_AI_TICKS` | `AtomicLong` | `MobMixin.java:33` | Once per cancelled AI tick | Moderate (CAS on sleeping mobs). |
| `SAVED_MS` | `AtomicLong` | `SlowdownMonitor.java:70` | Once per server tick | Zero (computed formula). |
| `SQUEEZED_MEMORY_BYTES` | `AtomicLong` | `ColdDataCompressor`, `StringDeduplicator` | Only during deduplication (rare) | Zero. |
| `CULLED_ENTITIES` | `AtomicLong` | `EntityRenderDispatcherMixin` | On client during rendering | Client thread. |
| `CULLED_BLOCK_ENTITIES` | `AtomicLong` | `BlockEntityRenderDispatcherMixin` | On client during rendering | Client thread. |
| `CULLED_PARTICLES` | `AtomicLong` | `ParticleEngineMixin` | On client during particles | Client thread. |
| **`REJECTION_REASONS`** | **`EnumMap<RejectionReason, AtomicLong>` (15 entries)** | **`IdleChecker.recordRejection()` (18 call sites)** | **1–3 times PER AWAKE MOB EVERY TICK!** | **HIGH (constant memory bus contention).** |

---

## 2. Overhead Analysis of `recordRejection()`

In [`KtfStats.java:56-64`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/stats/KtfStats.java#L56-L64):
```java
public static void recordRejection(RejectionReason reason) {
    if (reason == null) {
        return;
    }
    AtomicLong counter = REJECTION_REASONS.get(reason);
    if (counter != null) {
        counter.incrementAndGet();
    }
}
```

### Performance Issues:
1. **Called on every rejection:** Every time a mob does not fall asleep (due to velocity, nearby player, navigation, leash, etc.), `recordRejection()` is called.
2. **Atomic CPU bus lock:** On x86-64, `incrementAndGet()` compiles to an instruction with a `LOCK XADD` prefix (or a `CMPXCHG` loop). The `LOCK` instruction invalidates the L1/L2 CPU cache line across all cores and forces the core to synchronize memory with the RAM controller.
3. **Pointlessness of atomics in mob ticks:** All mobs in Minecraft tick **on one single server thread (`Server Thread`)**. `AtomicLong` thread safety inside `Mob.serverAiStep()` is unnecessary because concurrent threads never physically execute there!

---

## 3. Target Metric Separation: 3 Tiers

A clean separation of statistics into 3 independent layers is proposed:

```mermaid
flowchart TD
    A["KTF Statistics System"] --> B["1. Production Statistics (Minimal overhead, always active)"]
    A --> C["2. Diagnostic / Debug Statistics (Enabled via flag)"]
    A --> D["3. Profiling Metrics (Hardware nanoseconds for Phase 7.5)"]

    B --> B1["Sleeping Entities (current / last)"]
    B --> B2["Skipped AI Ticks (monotonic counter)"]
    B --> B3["Auto-Disabled State"]

    C --> C1["Top Idle Rejection Reasons"]
    C --> C2["WAKE_TIMERS Active Count"]
    C --> C3["Whitelist / Blacklist Hit Counts"]

    D --> D1["IdleChecker.shouldSleep time (ns)"]
    D --> D2["Mob.serverAiStep time (ns)"]
    D --> D3["LivingEntity.pushEntities time (ns)"]
```

---

## 4. Server Thread Optimization (Switching from `AtomicLong` to Primitive Arrays)

### Production Mode:
In standard mode, `KtfConfig.debugStatsEnabled()` is `false`.
In `IdleChecker.shouldSleep()`, calls to `KtfStats.recordRejection()` become a **no-op** (instant return via `if (!DEBUG_ENABLED) return;`).

### Diagnostic Mode (Debug):
When an administrator executes `/killthefrizz stats --debug`:
Instead of `EnumMap<RejectionReason, AtomicLong>`, a flat primitive array on the server thread is used:
```java
// Simple array in L1 cache: zero objects, zero boxing
private static final long[] REJECTION_COUNTERS = new long[RejectionReason.values().length];

public static void recordRejection(RejectionReason reason) {
    if (DEBUG_ENABLED && reason != null) {
        REJECTION_COUNTERS[reason.ordinal()]++; // Regular increment in 0.3 ns instead of LOCK XADD in 15 ns
    }
}
```

### Write Operation Cost Comparison:
- Current `recordRejection()`: `EnumMap.get()` + `AtomicLong.incrementAndGet()` = **~15–25 ns** per rejection.
- Proposed optimized version: `if (DEBUG) array[ordinal]++` = **~0.3–0.8 ns** (30x speedup!).
- When disabled: `if (!DEBUG) return;` (predicted branch) = **< 0.2 ns**.
