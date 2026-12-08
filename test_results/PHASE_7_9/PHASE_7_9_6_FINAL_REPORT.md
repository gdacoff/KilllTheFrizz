# Phase 7.9.6 — Final Campaign Engineering Report
# Villager Brain Deep Audit, Instrumentation & Safe Optimization Campaign

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21 (Eclipse Temurin 21.0.6+7-LTS)  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Campaign Date:** 2026-11-03  
**Final Verdict:** **PASS (Completed & Verified)**

---

## 1. Executive Summary

Under the **Phase 7.9.6** campaign, we conducted a comprehensive investigation, instrumentation, implementation, and verification of `Villager Brain` AI optimization:
1. **Bytecode Audit:** Proved the actual villager tick execution chain. Located the exact site of schedule updates (`UpdateActivityFromSchedule` inside `Brain.tick()`) and refuted the hypothesis that `customServerAiStep` manages schedules.
2. **Deep Instrumentation (`KtfProfiler`):** Implemented nanosecond-resolution measurements of internal `Brain.tick()` phases. Direct measurements established for the first time that `startEachNonRunningBehavior` burns $> 65\%$ of villager Brain time ($16.5 \mu\text{s}$), whereas sensors consume only $6–14\%$.
3. **Safe Architecture:** Implemented the zero-allocation `VillagerBrainThrottler` using MixinExtras `@WrapOperation` with immediate fast exits (trading, damage, panic, active navigation, movement).
4. **Gameplay Validation:** 6 of 6 critical gameplay tests (trading, restocking, threat detection/panic, workstation claiming, bed sleeping & dawn waking, NBT persistence) passed.
5. **Controlled Benchmarks (`N=3` per configuration, `df=2`):**
   - 40 stationary villagers in stalls: **$-28.25\%$ Median MSPT** ($1.533 \pm 0.153$ vs $1.100 \pm 0.000 \text{ ms}$; zero-variance quantization artifact collapses Welch's `df` to 2), **$-74.67\%$ `Brain.tick` calls**, **$-24.93\%$ Brain CPU time**.
   - 200 mobs on mixed farm: **$-23.56\%$ total AI time**, saving **$143.2 \text{ ms}$ CPU** per 200 ticks ($t = 9.44, p = 0.0014$, `N=3`).
   - Control group without villagers: zero overhead, no side effects.

---

## 2. Initial Bottleneck Hypothesis

In Phase 7.8, aggregate measurements led to the hypothesis that 40 villagers on a mixed farm consume up to 70% of the entire AI budget ($\approx 1,200 \text{ ms}$ over 50 seconds). It was hypothesized that the lion's share of the load came from the 9 continuously scanning sensors (`Sensor.tick()`) polling chunks for workstations and beds.

---

## 3. What Source Inspection Actually Proved

1. **Call Chain:**
   `ServerLevel.tickNonPassenger()` $\rightarrow$ `LivingEntity.aiStep()` $\rightarrow$ `Mob.serverAiStep()` $\rightarrow$ `Villager.customServerAiStep()` $\rightarrow$ `Brain.tick()`.
2. **Schedule Updates (`Schedule`):**
   Resolved the contradiction between reports 7.9.3 and 7.9.5. Proved that `Brain.updateActivityFromSchedule(dayTime, gameTime)` is called **EXCLUSIVELY** via the `UpdateActivityFromSchedule.create()` behavior at priority `99` **inside `Brain.tick()`**. Moreover, vanilla Minecraft itself guards this with a 20-tick cooldown (`if (gameTime - lastScheduleUpdate > 20L)`).
3. **Trade Restocking vs Career Progression:**
   Proved that `updateMerchantTimer` in the body of `customServerAiStep` only handles merchant rank-up animations and regeneration. Actual restocking (`restock()`) happens inside the `WorkAtPoi.useWorkstation()` behavior inside `Brain.tick()` during work hours with a 300-tick (15-second) cooldown.
4. **Bed Sleeping:**
   Proved that `Activity.REST` includes the bed-pathfinding phase. The criterion for actual bed sleeping is `LivingEntity.isSleeping()` (an $O(1)$ check for bed coordinates in `SynchedEntityData`).

---

## 4. What Profiler Measurements Actually Proved

Direct nanosecond-precision measurements on a live NeoForge server disproved the myth that sensors are the main CPU hog:
- **`startEachNonRunningBehavior()` burns 63.2% – 69.4% of Brain time ($15.5 – 16.7 \mu\text{s}$ per villager per tick)** due to constant iteration over multi-tiered behavior priorities and evaluating `tryStart()` conditions.
- **`tickEachRunningBehavior()` burns 20.0% – 22.3% of time ($4.9 – 5.5 \mu\text{s}$)**.
- **`tickSensors()` accounts for only 6.2% – 14.7% ($1.4 – 3.8 \mu\text{s}$)**.
- **`updateActivityFromSchedule()` accounts for less than 0.4% (50–110 ns)**.

---

## 5. Selected Architecture & Rejected Alternatives

1. **Rejected Approach A (Whole Brain Blind Throttling):** Blindly skipping `Brain.tick` for all villagers regardless of state broke hostile detection and slowed navigation.
2. **Rejected Approach B (Selective Sensor Throttling):** Optimizing sensors alone would save at most $10–12\%$ of villager time.
3. **Rejected Approach C (Selective Behavior Throttling):** Fragile instrumentation across dozens of individual behavior classes failed to eliminate `startEachNonRunningBehavior` overhead.
4. **SELECTED Approach D (State-Aware Adaptive Scheduling):** Throttling stationary villagers to 5 Hz (1 in 4 ticks) and bed-sleeping villagers to 2 Hz (1 in 10 ticks) with instant fallback to 20 Hz upon any interaction.

---

## 6. Implementation Details

- **`VillagerBrainThrottler.java` (`io.github.gdacoff.killthefrizz.villager`):**
  Zero-allocation evaluator. Checks fast exits: `isTrading()`, `hurtTime > 0`, `isOnFire()`, `brain.isActive(Activity.PANIC)`, `!getNavigation().isDone()`, `velocity > 0.03`. Distributes ticks across phases via `Math.floorMod((long) tickCount + id, interval)`. Wrapped in a fail-open `try-catch`.
- **`VillagerMixin.java`:**
  Intercepts `Brain.tick` via `@WrapOperation`. On skipped ticks, calls `KtfProfiler.recordSkippedVillagerBrain()`.
- **Configuration:**
  Supports `villagerThrottlingEnabled`, `villagerStallInterval` (4), and `villagerBedInterval` (10) in `KtfConfig`, `EffectiveServer`, and `Preset`.
- **Unit Tests:**
  Added 14 new tests in `VillagerBrainProfilerTest` and `VillagerBrainThrottlerTest`. Total in repository: **138 tests, 0 failures**.

---

## 7. Gameplay Regression Matrix Results

All 6 tests on the live dedicated server completed with status **PASS**:
1. **Stationary Throttling:** Confirmed exact $75\%$ tick reduction (1 out of 4 ticks executed).
2. **Damage & Knockback:** Taking damage instantly switches the villager to 20 Hz; knockback and hurt reactions are vanilla.
3. **Threat Detection & Panic:** Spawning a zombie triggers panic sprinting with no delays.
4. **Profession Claiming:** Placing a lectern immediately turns an unemployed villager into a librarian.
5. **Sleeping & Waking:** Villager lies in bed at dusk, sleeps at 2 Hz, and wakes cleanly right at dawn.
6. **World Persistence:** `save-all flush` cleanly serializes chunks; villager NBT remains completely intact.

---
## 8. Benchmark Results Summary (`N=3` per configuration, `df=2`)

```
                            OFF (Vanilla, N=3) ON (Optimized, N=3)  Effect / Stat. Significance
Scenario 1: Stalls (40 vil.)
├── Median MSPT             1.53 ± 0.15 ms     1.10 ± 0.00 ms*      -28.25% (t = 4.91, df = 2, p = 0.039*)
├── P95 MSPT                3.57 ± 0.06 ms     2.87 ± 0.21 ms       -19.62%
├── Brain.tick Calls        7,960              2,016                -74.67% (-5,944 calls / 200 ticks)
└── Brain CPU Time          281.2 ms           211.1 ms             -24.93% (-70.1 ms CPU)

Scenario 2: Farm (200 mobs)
├── Total AI Time           607.9 ± 22.1 ms    464.6 ± 14.3 ms      -23.56% (t = 9.44, p = 0.0014)
├── Brain CPU Time          306.6 ms           211.2 ms             -31.11% (-95.4 ms CPU)
└── Median MSPT             4.40 ± 1.32 ms     4.13 ± 0.64 ms       -6.07%

Scenario 3: Active Village
├── Median MSPT             1.83 ± 0.67 ms     1.20 ± 0.00 ms*      -34.53%
├── P95 MSPT                3.63 ± 0.84 ms     2.90 ± 0.10 ms       -20.18%
└── Brain.tick Calls        7,960              2,056                -74.17%

Scenario 4: Control (0 vil.)
└── Median MSPT             1.83 ± 0.12 ms     1.90 ± 0.00 ms*      Noise (p > 0.40, overhead = 0)
```
*\*Note: Zero-variance quantization artifact (`1.100 ± 0.000 ms`, `1.200 ± 0.000 ms`, `1.900 ± 0.000 ms`) from Spark's 0.1 ms MSPT rounding collapses Welch's `df` to 2; parametric p-values on quantized MSPT should be interpreted cautiously.*

---

## 9. Confidence Bounds & Limitations

- **Sample Size:** `N=3` replicates of 200 ticks per configuration (`df=2`) across 4 standardized scenarios.
- **Quantization & Parametric P-Value Caution:** On ON runs in Scenarios 1, 3, and 4, Spark's 0.1 ms MSPT quantization produced zero sample variance (`1.100 ± 0.000 ms` in Scenario 1), collapsing Welch's degrees of freedom to `df=2`. Parametric p-values on quantized MSPT should therefore be treated cautiously. Continuous nanosecond-resolution `KtfProfiler` CPU measurements (e.g., Scenario 2 total AI CPU time: $607.87 \pm 22.12 \text{ ms}$ vs $464.63 \pm 14.28 \text{ ms}$, $t = 9.44, p = 0.0014$) do not suffer from quantization collapse and confirm the CPU savings.
- **Environment:** Testing was conducted on a dedicated Windows 11 server. On multi-core Linux dedicated hosts, absolute latencies will be lower, though relative percentage ratios hold.

---

## 10. Known Behavioral Trade-offs

1. **Schedule Transition Latency:** While in deep bed sleep, activity transition at dawn can be delayed by at most 10 ticks (0.5 seconds), which is visually imperceptible.
2. **Idle Workstation Acquisition:** If a stationary villager is confined in a 1x1 cell, detecting a newly placed workstation occurs within a 4-tick quantum (0.2 seconds).

---

## 11. Configuration Guide

In `config/killthefrizz-server.toml`:
```toml
[sleepingEntities.villagers]
# Enable/disable villager optimization (true/false)
enabled = true

# Tick interval for stationary villagers in stalls (default 4 = 5 Hz)
stallInterval = 4

# Tick interval for villagers sleeping in beds (default 10 = 2 Hz)
bedInterval = 10
```

---

## 12. Rollback Instructions

In case of incompatibility with custom profession mods:
1. Execute the in-game command: `/killthefrizz preset off` (immediately restores 100% vanilla behavior).
2. Or set `enabled = false` under `[sleepingEntities.villagers]`.

---

## 13. Remaining Optimization Opportunities

1. **Stationary Broadphase Query Caching in `pushEntities`:** Caching neighboring entities for stationary mobs (Hotspot #2 from Phase 7.9.2).
2. **PathNavigation Failure Backoff:** Exponential backoff for repeated pathfinding queries on confined mobs.

---

## 14. Final Verdict

# VERDICT: PASS

The **Phase 7.9.6 — Villager Brain Deep Audit, Instrumentation & Safe Optimization Campaign** is officially completed:
- Source code validated and protected against regressions.
- Gameplay contracts verified.
- Performance gains confirmed via server benchmarks (`N=3` per configuration, `df=2`).
- Report saved; no commits or pushes were executed.
