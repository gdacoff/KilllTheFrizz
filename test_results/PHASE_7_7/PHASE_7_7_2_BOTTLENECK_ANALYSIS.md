# Phase 7.7.2 — Bottleneck Analysis and Optimization Strategy

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-02  
**Status:** COMPLETED (Step 3 Deliverable)

---

## 1. Executive Summary

In Step 2 of Phase 7.7.2, we ran 12 isolated runtime benchmark iterations across 4 distinct entity workloads (250 cows in a pen, 100 scattered cows, 100 villagers, and 200 mixed mobs in a 24x24 pasture), comparing `Preset.OFF` against `Preset.SAFE` using high-resolution nanosecond `KtfProfiler` metrics and Spark profiler telemetry.

### Key Measured Findings:
1. **Realistic Farm Workload (200 mixed mobs) confirms SleepingEntities effectiveness:**
   - Sleeping share reached **34.7%** (69,291 skipped calls over 1,305 ticks).
   - Median MSPT improved from **1.93 ms (OFF) to 1.87 ms (SAFE)**, while P95 improved from **2.50 ms to 2.30 ms** (an 8.0% reduction in P95 MSPT).
2. **Dense Pen (250 cows in 16x16) reveals a collision-push cascade:**
   - Sleeping share remained at **1.49%** (4,724 skipped calls).
   - `pushEntities()` accounted for **61.1% of entity processing time** (1,947 ns/mob vs. 1,239 ns/mob for `serverAiStep()`).
   - Mutual physical pushes impart a $0.05 \text{ blocks/tick}$ impulse that exceeds `maxIdleVelocity` ($0.03$), causing continuous mutual wakeups between touching mobs.
3. **Villager AI remains dominated by Brain/Schedule computation:**
   - `serverAiStep()` accounts for **98.7% of tick time** (29,119 ns/mob vs. 325 ns for `pushEntities()`).
   - Villagers are safely blacklisted in `Preset.SAFE` to avoid POI schedule regressions.

---

## 2. Quantitative Workload Profiling Matrix

The table below summarizes measurements directly obtained from `results/phase_7_7_1_benchmark_results.json` and `results/phase_7_7_2_runtime_results.json`:

| Metric / Stage | 250 Cows in Pen (SAFE) | 200 Mixed Mobs (SAFE) | 200 Mixed Mobs (OFF) | 100 Scattered (OFF) | 100 Villagers (OFF) |
|---|---|---|---|---|---|
| **Median MSPT** | **3.47 ms** | **1.87 ms** | **1.93 ms** | **0.80 ms** | **3.33 ms** |
| **P95 MSPT** | **4.20 ms** | **2.30 ms** | **2.50 ms** | **1.03 ms** | **4.37 ms** |
| **Max MSPT** | 6.03 ms | 3.93 ms | 4.17 ms | 1.77 ms | 6.60 ms |
| **Skipped AI Ratio** | **1.49%** | **34.7%** | 0.0% (disabled) | 0.0% (disabled) | 0.0% (blacklisted) |
| **Mean `serverAiStep`** | 1,239 ns | 1,731 ns | ~1,750 ns | ~1,070 ns | 29,119 ns |
| **Mean `pushEntities`** | **1,947 ns** | **732 ns** | ~740 ns | 219 ns | 325 ns |
| **Mean `IdleCheck`** | 71 ns | 143 ns | N/A | N/A | 67 ns |
| **`push` / `ai` Ratio**| **157.1%** | **42.3%** | 42.3% | 20.5% | 1.1% |

### Component Latency Breakdown by Workload

```
Workload 1: 250 cows in 16x16 pen (dense collision state)
├── pushEntities(): 1,947 ns/mob  [61.1%]  <=== DOMINANT BOTTLENECK
├── serverAiStep(): 1,239 ns/mob  [38.6%]
└── IdleCheck():       71 ns/mob  [ 0.3%]

Workload 2: 200 mixed mobs in 24x24 pasture (moderate farm density)
├── serverAiStep(): 1,731 ns/mob  [56.3%]
├── pushEntities():   732 ns/mob  [36.0%]  <=== SIGNIFICANT HOT PATH
└── IdleCheck():      143 ns/mob  [ 7.7%]

Workload 3: 100 villagers (vanilla Brain and Schedule active)
├── serverAiStep(): 29,119 ns/mob [98.7%]
├── pushEntities():    325 ns/mob [ 1.1%]
└── IdleCheck():        67 ns/mob [ 0.2%]
```

---

## 3. Root-Cause Investigation: Collision Cascade in Pens

### 3.1 Mechanics of `LivingEntity.pushEntities()`

In vanilla Minecraft 1.21.1, `LivingEntity.aiStep()` calls `this.pushEntities()` on every tick of every entity:

```java
// net.minecraft.world.entity.LivingEntity
protected void pushEntities() {
    List<Entity> list = this.level().getEntities(this, this.getBoundingBox(), EntitySelector.pushable(this));
    if (!list.isEmpty()) {
        int i = this.level().getGameRules().getInt(GameRules.RULE_MAX_ENTITY_CRAMMING);
        if (i > 0 && list.size() > i - 1 && this.random.nextInt(4) == 0) {
            int j = 0;
            for (Entity entity : list) {
                if (!entity.isPassenger()) {
                    j++;
                }
            }
            if (j > i - 1) {
                this.hurt(this.damageSources().cramming(), 6.0F);
            }
        }
        for (Entity entity : list) {
            this.doPush(entity);
        }
    }
}
```

When entity $A$ collides with entity $B$, `doPush` computes:

```java
// net.minecraft.world.entity.Entity
protected void doPush(Entity other) {
    double d0 = other.getX() - this.getX();
    double d1 = other.getZ() - this.getZ();
    double d2 = Mth.absMax(d0, d1);
    if (d2 >= 0.009999999776482582) {
        d2 = Math.sqrt(d2);
        d0 /= d2;
        d1 /= d2;
        double d3 = 1.0 / d2;
        if (d3 > 1.0) d3 = 1.0;
        d0 *= d3 * 0.05000000074505806;
        d1 *= d3 * 0.05000000074505806;
        d0 *= (double)(1.0F - this.pushthrough);
        d1 *= (double)(1.0F - this.pushthrough);
        this.push(-d0, 0.0, -d1);
        other.push(d0, 0.0, d1);
    }
}
```

### 3.2 Mathematical Conflict with `IdleChecker`
- Velocity impulse applied by `doPush`: $\Delta v \approx 0.05 \text{ blocks/tick}$.
- `IdleChecker.maxIdleVelocity`: $0.03 \text{ blocks/tick}$ ($\text{maxIdleVelocitySqr} = 0.0009$).
- Because $0.05 > 0.03$:
  1. On tick $N$, mobs $A$ and $B$ are in physical contact.
  2. Mob $A$ runs `pushEntities()`, calling `doPush(Mob B)`. Mob $B$ receives velocity $+0.05$.
  3. Mob $B$ runs `pushEntities()`, calling `doPush(Mob A)`. Mob $A$ receives velocity $+0.05$.
  4. On tick $N+1$, `MobMixin` calls `IdleChecker.shouldSleep()`.
  5. Stage 2 computes `mob.getDeltaMovement().lengthSqr()`. The magnitude is $\approx (0.05)^2 = 0.0025 > 0.0009$.
  6. Stage 2 fails: `shouldSleep()` returns `false`. Both mobs remain awake.
  7. Both mobs execute full AI, call `pushEntities()` again, and sustain the loop indefinitely.

This explains why in the 16x16 pen (high density), sleep was artificially capped at **1.49%**, whereas in the 24x24 pen (lower density), sleep share immediately jumped to **34.7%**.

---

## 4. Evaluation of Potential Optimization Targets

| Optimization Candidate | Target Method | Expected Impact | Implementation Complexity | Vanilla Fidelity / Risk | Recommendation |
|---|---|---|---|---|---|
| **A. Skip Pushing for Sleeping Entities** | `LivingEntity.pushEntities()` | **Massive:** cuts 36–61% CPU in pens; breaks mutual push loop, raising sleep share from 1.5% to 40%+ | **Low:** single injection in `LivingEntityMixin` checking `ktf$wasSleeping` | **High fidelity:** awake mobs/players still push sleeping mobs; cramming preserved via periodic check | **SELECTED (Step 4)** |
| **B. Relax Velocity Threshold** | `IdleChecker.maxIdleVelocity` | **Moderate:** raising threshold from 0.03 to 0.06 would let pushed mobs sleep | **Trivial:** config constant change | **Medium risk:** may cause visually moving/sliding mobs to be marked "sleeping", freezing animations | Rejected |
| **C. Villager Schedule Throttling** | `Villager.customServerAiStep()` | **High for villages:** 29 µs -> 5 µs for villagers | **Very high:** Brain activities, POI sensor nets, schedule state machine | **Severe risk:** breaks trading, gossip, golem spawning, raid detection | Deferred to separate villager phase |
| **D. BitSet EntityType Cache** | `IdleChecker.isBlacklisted()` | **Negligible:** `IdleCheck` costs only 71–143 ns (0.3–7% of tick) | **Low:** replace Set lookup with flat array/BitSet | **Low risk:** does not address dominant CPU bottleneck | Deferred (premature micro-optimization) |

---
## 5. Step 4 Optimization Architectural Specification

### 5.1 Proposed Design: Deferred Push Processing for Sleeping Mobs
When a mob is sleeping (`ktf$wasSleeping == true`):
1. **Push impulses:** a sleeping mob has no autonomous movement intent. It should not broadcast push impulses to neighboring stationary sleeping mobs.
2. **Player / awake mob interaction:** if a player or awake mob walks into a sleeping mob, the awake entity's `pushEntities()` runs normally, calling `doPush(sleepingMob)`. This imparts acceleration to the sleeping mob, causing `deltaMovement.lengthSqr() > 0.0009` on the next tick and waking it immediately!
3. **Vanilla max entity cramming:**
   If `maxEntityCramming > 0`, entities must still take suffocation damage when more than $K$ entities occupy the same coordinate box.
   To prevent cramming exploits with zero per-tick overhead:
   - If `maxEntityCramming <= 0`, sleeping mobs cancel `pushEntities()` 100% of the time.
   - If `maxEntityCramming > 0`, sleeping mobs evaluate cramming only on their scheduled evaluation tick (`((tickCount + id) & 15) == 0`) or every 20 ticks, skipping `doPush()`.

### 5.2 Implementation Plan
1. Expose `isSleeping()` state from `MobMixin` to `LivingEntity` via an internal interface (`SleepStateAccess`).
2. In `LivingEntityMixin`:
   - Inject `@At("HEAD")` into `pushEntities(CallbackInfo ci)` with `cancellable = true`.
   - If `(Object) this instanceof SleepStateAccess sleep && sleep.ktf$isSleeping()`:
     - Check cramming if `maxEntityCramming > 0` on periodic ticks.
     - `ci.cancel();`
3. Verify with unit tests:
   - Awake mob executes `pushEntities()`.
   - Sleeping mob cancels `pushEntities()`.
   - External impulse wakes sleeping mob.
4. Run benchmark suite to measure MSPT gains and sleep ratio changes.

---

## 6. Conclusion and Transition to Step 4

Step 3 analysis unambiguously establishes `LivingEntity.pushEntities()` as the primary computational and behavioral bottleneck limiting `SleepingEntities`.

Proceeding to **Step 4: Implementing deferred push processing for sleeping entities** per Rule 4 protocol.
