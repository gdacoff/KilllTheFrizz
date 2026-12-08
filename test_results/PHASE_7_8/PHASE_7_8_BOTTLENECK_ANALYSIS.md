# Phase 7.8 — Bottleneck Analysis: Measured Profiler Investigation

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-02  
**Telemetry Source:** Phase 7.8 Controlled A/B Benchmarks (30 iterations)

---

## 1. Executive Summary

Following validation and confirmation of statistically significant improvements from Phase 7.7.1 (Awake Entity Early Exit) and Phase 7.7.2 (Sleeping Entity Push Deferral) — (-11.9% MSPT in mixed farms, -16.4% push time in dense pens) — Phase 7.8 conducted an empirical post-optimization audit to identify the **next dominant server-side bottlenecks** strictly from measured nanosecond telemetry.

### Primary Measured Bottlenecks:
1. **Villager Brain and POI Evaluation (Dominant AI Bottleneck):**
   - In Scenario B (200 entities: 160 passive + 40 villagers), the 40 villagers consumed **$1,200 \text{ ms}$ out of $1,389 \text{ ms}$ of total AI time (~86.4% of total AI CPU time)**, averaging **$\approx 30,000 \text{ ns}$ per villager per tick**.
   - Villagers are blacklisted in `Preset.SAFE` to protect trading and schedule invariants. As a result, 40 villagers consume more CPU time than 400 cows.
2. **Residual Spatial Broadphase in `pushEntities()` in Dense Pens:**
   - In Scenario A (250 cows in a pen), `pushEntities()` still accounts for **$429.74 \text{ ms}$ out of $723.06 \text{ ms}$ ($59.4\%$ of total entity processing time)**.
   - Although sleeping cows skip push execution, the remaining awake cows still execute costly broadphase AABB queries via `level().getEntities()` every tick.
3. **Continuous `PathNavigation` Execution in Passive Mobs:**
   - Active awake cows and pigs continuously execute `PathNavigation.tick()` and `RandomStrollGoal`, even when enclosed in small pens with zero reachable unblocked nodes.

---

## 2. Empirical Latency Breakdown by Workload

```
Scenario B: 200 Mixed Mobs (160 passive + 40 villagers in 24x24)
Total Entity Time in SAFE: 1,664.2 ms / 1,104 ticks
├── 40 Villagers serverAiStep():     ~1,200.0 ms  [72.1%]  <=== DOMINANT BOTTLENECK #1
├── 160 Passive serverAiStep():        ~189.4 ms  [11.4%]
├── 200 Mobs pushEntities():           ~245.4 ms  [14.7%]
└── 200 Mobs IdleCheck():               ~29.4 ms  [ 1.8%]

Scenario A: 250 Cows in a 16x16 Pen
Total Entity Time in SAFE: 723.1 ms / 1,104 ticks
├── pushEntities() (active cows):       429.7 ms  [59.4%]  <=== DOMINANT BOTTLENECK #2
├── serverAiStep() (active cows):       275.2 ms  [38.1%]
└── IdleCheck() (all cows):              18.1 ms  [ 2.5%]
```

---

## 3. Deep-Dive Analysis of Dominant Bottlenecks

### 3.1 Bottleneck #1: Villager Brain, Sensors, and POI Network
- **Mechanism:** In Minecraft 1.21.1, `Villager.customServerAiStep()` delegates to `Brain.tick(ServerLevel, LivingEntity)`:
  1. **Sensor Evaluation:** Villagers run up to 8 continuous sensors (`NearestLivingEntities`, `VillagerBabies`, `NearestBed`, `VillagerHostiles`, `SecondaryPoiSensor`, etc.) querying surrounding chunks and POI registries.
  2. **Activity and Schedule:** Transitions among `WORK`, `REST`, `MEET`, and `IDLE` trigger continuous spatial lookups for workstations and meeting bells.
  3. **Pathfinding Re-evaluation:** When pathfinding to a bed or workstation, `PathNavigation` repeatedly recomputes 3D voxel node graphs.
- **Latency Disparity:**
  - Standard passive mob (cow / pig): $\approx 1,160 \text{ ns/tick}$.
  - Villager: $\approx 29,000 - 30,000 \text{ ns/tick}$ (**$25\times$ more expensive than a passive mob!**).
- **Safety Boundary:** In Phases 7.1–7.7, villagers were intentionally excluded from sleeping to avoid breaking iron golem spawning, raid detection, and trade restock cycles. However, as established in the Phase 7.4 architectural study, idle villagers (outside work/meeting hours or with completed navigation) can safely throttle sensor execution without affecting village state machines.

### 3.2 Bottleneck #2: Spatial Query Broadphase in `LivingEntity.pushEntities()`
- **Mechanism:** In vanilla `LivingEntity.pushEntities()`:
  ```java
  List<Entity> list = this.level().getEntities(this, this.getBoundingBox(), EntitySelector.pushableBy(this));
  ```
  Although sleeping mobs defer `pushEntities()`, every awake mob in a dense pen calls `level().getEntities()`, iterating over the chunk entity slice.
  In a 16x16 pen with 250 entities, each active entity queries a slice containing 250 bounding boxes, producing $O(k^2)$ spatial query overhead.
- **Opportunity:** When an awake mob has no movement intent and zero velocity, or when the entity's AABB has not moved since the previous tick, the broadphase spatial lookup can be cached or throttled.

---

## 4. Prioritized Architectural Recommendations for Phase 7.9

Strictly based on empirical profiler measurements, the recommended engineering priorities for Phase 7.9 are:

| Priority | Optimization Target | Target Component | Expected Impact | Implementation Complexity | Vanilla Invariant Risk |
|---|---|---|---|---|---|
| **Priority 1** | **Adaptive Villager Sensor Throttling** | `Villager.customServerAiStep()` / `Brain.tick()` | **Massive (50–70% village tick time reduction)**: would reduce villager latency from 30 μs to <10 μs | Medium (requires schedule-aware gating) | Low (preserve trade restocking, panic, and raid sensors) |
| **Priority 2** | **Broadphase Spatial Query Caching in Dense Pens** | `LivingEntity.pushEntities()` | **High in pens (20–30% push time reduction)**: avoids redundant spatial lookups for stationary awake mobs | Medium | Low (invalidate cache on movement/damage) |
| **Priority 3** | **PathNavigation Pruning in Enclosed Pens** | `PathNavigation.tick()` | **Moderate**: suppresses repeated path searches when the destination is unreachable | High | Medium (risk of mobs missing broken fences) |

---

## 5. Phase 7.8 Gate Decision and Conclusion

Per the evaluation criteria defined in `PHASE_7_8_BENCHMARK_PLAN.md`:

### Verdict: **PASS**
1. **Performance Improvements Are Reproducible:** Across 5 independent alternating pairs ($N=5$ per configuration), Scenario B demonstrated a net median MSPT reduction of $-11.88\%$ and a P95 MSPT reduction of $-10.48\%$ ($\sim 3.9\sigma$ separation).
2. **Zero Measurable Control Penalty:** Scenario C showed $+0.0019 \text{ ms/tick}$ ($0.0037\%$ of the tick budget), well within normal runtime jitter.
3. **Zero Gameplay Regressions:** All 10 gameplay and physics invariants passed with 100% accuracy.
4. **Next Bottleneck Identified:** Villager brain and sensor computation is empirically established as the primary server-side bottleneck for Phase 7.9.

*Per strict requirements, no production code modifications were made during Phase 7.8.*
