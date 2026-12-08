# Audit 1: IdleChecker Hot Path and Execution Sequence

**Module:** `io.github.gdacoff.killthefrizz.sleeping.IdleChecker`  
**Caller Class:** `MobMixin.java` (`HEAD` of `Mob.serverAiStep()`)  
**Call Frequency:** 20 times per second per mob in the world.  
**Audit Mode:** READ-ONLY.  

---

## 1. Exact Execution Sequence of `IdleChecker.shouldSleep()`

On every call to `Mob.serverAiStep()` in the current Phase 7.1 implementation, the following chain executes:

```mermaid
flowchart TD
    Start["MobMixin.ktf$onServerAiStep()"] --> C1["1. Common & Server Config Check"]
    C1 --> C2["2. isForceAwake(mob) (ConcurrentHashMap)"]
    C2 --> C3["3. hurtTime > 0 || isOnFire()"]
    C3 --> C4["4. getTarget() != null"]
    C4 --> C5["5. !onGround() || isFallFlying()"]
    C5 --> C6["6. isInWater() || isInLava()"]
    C6 --> C7["7. getDeltaMovement() > maxIdleVelocitySqr"]
    C7 --> C8["8. isPassenger() || isVehicle() || isLeashed()"]
    C8 --> C9["9. !getActiveEffects().isEmpty()"]
    C9 --> C10["10. !getNavigation().isDone()"]
    C10 --> C11["11. Heartbeat check (tickCount + id % heartbeat == 0)"]
    
    C11 --> EvalCheck{"wasSleeping && !isEvalTick?"}
    EvalCheck -->|YES (Sleeping mob, not 20th tick)| FastReturn["CURRENT_TICK_SLEEPING.incrementAndGet()\nreturn true;"]
    
    EvalCheck -->|NO: wasSleeping == false OR isEvalTick| Stage4["4. EXPENSIVE EVALUATION"]
    Stage4 --> S1["hasNearbyAlivePlayer(sleepRadius)"]
    S1 --> S2["instanceof TamableAnimal && isTame()"]
    S2 --> S3["instanceof Animal && isInLove()"]
    S3 --> S4["isBaby()"]
    S4 --> S5["BuiltInRegistries.ENTITY_TYPE.getKey()"]
    S5 --> S6["id.toString() (String Allocation!)"]
    S6 --> S7["entityBlacklistSet().contains(idStr)"]
    S7 --> EndSuccess["CURRENT_TICK_SLEEPING.incrementAndGet()\nreturn true;"]
```

---

## 2. Operation Analysis and Estimated Cost

| # | Operation / Check | Execution Frequency | Estimated Cost | Cacheable | Risks and Defects of Current Implementation |
|---|---|---|---|---|---|
| 1 | `KtfConfig.getEffectiveCommon().enabled()` | Every call (100%) | ~1–2 ns | Yes (local reference) | Volatile config field read. Negligible overhead. |
| 2 | `isForceAwake(mob)` | Every call (100%) | **~25–45 ns** | **Yes (on entity)** | **`mob.getUUID()` call, UUID hashing, `ConcurrentHashMap` lookup. Boxing allocation.** |
| 3 | `mob.hurtTime > 0 || mob.isOnFire()` | Every call (100%) | ~1–2 ns | No (dynamic) | Direct primitive field reads. Optimal. |
| 4 | `mob.getTarget() != null` | Every call (100%) | ~1–2 ns | No (dynamic) | Reference read. Optimal. |
| 5 | `!mob.onGround() || mob.isFallFlying()` | Every call (100%) | ~2–4 ns | No (dynamic) | Entity flag reads. Optimal. |
| 6 | `mob.isInWater() || mob.isInLava()` | Every call (100%) | ~4–8 ns | No (dynamic) | Fluid tag bitmask checks. Fast. |
| 7 | `getDeltaMovement().horizontalDistanceSqr()` | Every call (100%) | ~3–5 ns | No (dynamic) | `Vec3` already created in tick physics; computes $x^2 + z^2$. |
| 8 | `isPassenger() || isVehicle() || isLeashed()` | Every call (100%) | ~3–5 ns | No (dynamic) | Vehicle/passenger reference checks. Fast. |
| 9 | `!mob.getActiveEffects().isEmpty()` | Every call (100%) | ~4–8 ns | No (dynamic) | `getActiveEffects()` returns `this.activeEffects.values()`. Creates a Collection view. Better to check `getActiveEffectsMap().isEmpty()`. |
| 10 | `!mob.getNavigation().isDone()` | Every call (100%) | ~2–4 ns | No (dynamic) | Checks `path == null || path.isDone()`. Optimal. |
| 11 | `heartbeatTicks` modulo remainder | Every call (100%) | ~2–3 ns | No | `Math.floorMod(long, long)` arithmetic. Optimal. |
| **12** | **Interval exit `wasSleeping && !isEvalTick`** | Every call (100%) | ~2 ns | - | **CRITICAL LOGIC DEFECT (see section 3).** |
| 13 | `hasNearbyAlivePlayer(sleepRadius)` | **100% of ticks for all awake mobs** | **~80–250 ns** | **Yes (interval)** | **Iterates over world player list. Called EVERY TICK for awake mobs!** |
| 14 | `TamableAnimal`, `Animal`, `Baby` | On eval ticks or awake mobs | ~2–4 ns | Partially | `instanceof` checks. Fast. |
| 15 | `BuiltInRegistries.ENTITY_TYPE.getKey()` | On eval ticks or awake mobs | ~15–30 ns | **Yes (IdentityMap)** | Registry lookup for `ResourceLocation`. |
| 16 | `id.toString()` | On eval ticks or awake mobs | **~40–80 ns** | **Yes (statically)** | **Allocates a new `new String()` on the heap every tick for awake mobs!** |
| 17 | `entityBlacklistSet().contains(idStr)` | On eval ticks or awake mobs | ~15–25 ns | **Yes (IdentityMap)** | String hashing and `HashSet` lookup. |
| 18 | `KtfStats.recordRejection()` | On every `return false` | **~10–20 ns** | **DEBUG only** | **Atomic CPU bus lock `AtomicLong.incrementAndGet()` on every rejection.** |

---

## 3. Critical Defect: Overhead on Awake Mobs

In [`IdleChecker.java:98`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java#L98), there is the condition:
```java
if (wasSleeping && !isEvalTick) {
    KtfStats.CURRENT_TICK_SLEEPING.incrementAndGet();
    return true;
}
```

### Consequence for Awake Mobs:
- If a mob is **awake** (`wasSleeping == false`), the condition `wasSleeping && !isEvalTick` is **always false**.
- An awake mob (for instance, 180 cows in a pen pushing one another, or mobs near a player) **falls through into Stage 4 every tick**!
- Every tick, for every awake mob, the following are called:
  1. `hasNearbyAlivePlayer()` — spatial scan over players.
  2. `id.toString()` — new `String` allocation on the Java Heap.
  3. `contains(idStr)` — string lookup in a `HashSet`.
  4. `KtfStats.recordRejection()` — atomic CAS `AtomicLong.incrementAndGet()`.

**With 200 awake mobs on a server:**
- 200 mobs $\times$ 20 ticks = **4,000 string allocations per second**.
- 4,000 `hasNearbyAlivePlayer()` player checks per second.
- 4,000 `AtomicLong` bus locks per second.
- The sleep manager spends significant CPU time specifically on the mobs it **cannot put to sleep**!

---
## 4. Study of Sparse Checking for Awake Mobs

Proposed pattern:
```java
boolean evalTick = ((mob.tickCount + mob.getId()) & 15) == 0;
if (!wasSleeping && !evalTick) {
    return false;
}
```

### Analysis Across 7 Verification Questions:

1. **Where should the check be placed?**  
   Strictly at the very beginning of `shouldSleep()`, immediately after the global mod-enabled flags:
   - If the mob is awake and this tick is not its personal eval tick (`& 15 != 0`), the method **immediately returns `false` in 1 nanosecond**.
   - `isForceAwake`, velocity checks, navigation, players, and lists are all skipped.
2. **Which checks must remain per-tick?**  
   Only checks for **waking an already sleeping mob** (`wasSleeping == true`):
   - Damage (`hurtTime > 0`), fire, acquiring a target (`getTarget() != null`), losing ground support (`!onGround()`), navigation (`!navigation.isDone()`), `heartbeat`.
   - For an awake mob, these checks are unnecessary — it is already awake!
3. **Does this introduce a sleep-entry delay?**  
   Yes, the delay will be between 0 and 15 ticks (on average 8 ticks / 0.4 seconds).  
   *Impact assessment:* **Exclusively positive**. A mob should not fall asleep instantaneously on the very first millisecond it stops. A 0.4s delay acts as a natural transient filter.
4. **Does it break damage handling, navigation, or impulses?**  
   **No!** Returning `false` means `Mob.serverAiStep()` is **not cancelled**. The mob runs a full vanilla AI tick, handling damage, targets, movement, and navigation without the slightest delay.
5. **Does it miss any important events?**  
   No. The only thing deferred is the moment of transition from awake to sleeping. All world events (damage, explosions, interactions) are processed by standard Minecraft code.
6. **Interaction with `ktf$wasSleeping`:**  
   The `ktf$wasSleeping` field stays `false` across the 15 non-eval ticks. On the 16th tick (`evalTick == true`), the full eligibility check runs. If all conditions are met, the mob transitions to `ktf$wasSleeping = true`.
7. **Behavior across different mob types:**  
   Offsetting by `mob.getId()` evenly spreads the 16-tick cycle across server ticks: exactly $1/16$ of the population is checked for sleep eligibility on each tick.

### Safe Implementation Design (Phase 8 Architectural Pattern):
```java
public static boolean shouldSleep(Mob mob, boolean wasSleeping) {
    // 1. Fast filter for awake mobs (93.75% of calls cut off in 1 CPU cycle)
    if (!wasSleeping && ((mob.tickCount + mob.getId()) & 15) != 0) {
        return false;
    }
    
    // 2. For sleeping mobs — per-tick fast wake checks
    if (wasSleeping) {
        if (mob.hurtTime > 0 || mob.isOnFire() || mob.getTarget() != null 
            || !mob.onGround() || !mob.getNavigation().isDone()) {
            return false;
        }
        // Interval skip for sleeping mobs
        if (((mob.tickCount + mob.getId()) & 15) != 0) {
            return true;
        }
    }
    
    // 3. Full evaluation (called only once every 16 ticks)
    return evaluateFullSleepConditions(mob);
}
```
**Effect:** Reduces `IdleChecker` CPU time on awake mobs by **~90%**.
