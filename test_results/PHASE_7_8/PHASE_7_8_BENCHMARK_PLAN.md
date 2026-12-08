# Phase 7.8 — Controlled Benchmark Plan and Regression Gate

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-02  
**Status:** APPROVED / IN EXECUTION

---

## 1. Purpose and Scope

The purpose of Phase 7.8 is to conduct a statistically rigorous controlled performance evaluation of the completed SleepingEntities optimization (Phase 7.7.1 *Awake Entity Hot Path Optimization* and Phase 7.7.2 *Sleeping Entity Push Deferral*).

This evaluation will:
1. Determine whether observed performance gains are reproducible across multiple independent runs.
2. Quantify exact latency reductions across dense, mixed, and control workloads.
3. Verify that non-sleeping entities and control workloads incur no meaningful performance overhead.
4. Establish the next dominant server-side bottleneck based on measured empirical profiler data.

---

## 2. Strict Constraints and Environment Isolation

- **Zero Production Source Changes:** No modifications to production code throughout this benchmark phase.
- **Git State Protection:** Strictly no commits, pushes, rebases, or destructive git operations.
- **File Preservation:** Preserve all existing benchmark datasets, reports, and the untracked user markdown artifact (Cyrillic filename).
- **Testbed Isolation:** Execution strictly confined to `test-environment/server` running against locally compiled classes.
- **Data Integrity:** No fabricated metrics; clear separation between measured values and estimates.

---

## 3. Test Environment Specifications

| Parameter | Specification |
|---|---|
| **Minecraft Version** | 1.21.1 |
| **NeoForge Version** | 21.1.265 |
| **Java Runtime** | Eclipse Temurin 21.0.6+7-LTS (64-Bit Server VM) |
| **JVM Arguments** | `-Xms4G -Xmx4G -XX:+UseG1GC` |
| **Mod Environment** | KillTheFrizz (development build) + Spark 1.10.124 |
| **World Conditions** | `doDaylightCycle false` (time 6000), `doWeatherCycle false`, `doMobSpawning false` |
| **Force-Loaded Chunks** | Pre-generated and force-loaded `[-48, -48]` to `[48, 48]` |
| **Measurement Tooling** | Spark 1.10.124 (`spark health`, `spark gc`) + `KtfProfiler` (nanosecond telemetry) |

---

## 4. Benchmark Configurations

### Configuration A — OFF (Vanilla Baseline)
- **Command:** `killthefrizz preset OFF`
- **Effective Config:** `EffectiveServer.sleepingEnabled = false`.
- **Behavior:**
  - `MobMixin.serverAiStep()` executes vanilla AI every tick (`ci.cancel()` never invoked).
  - `LivingEntityMixin.pushEntities()` executes vanilla push logic every tick.
  - `ktf$wasSleeping` is unconditionally `false`.
  - `KtfProfiler` remains active to capture vanilla baseline latencies and call counts.

### Configuration B — SAFE (Optimized Candidate)
- **Command:** `killthefrizz preset SAFE`
- **Effective Config:** `EffectiveServer.sleepingEnabled = true`, `sleepRadius = 64`, `heartbeatTicks = 20`.
- **Behavior:**
  - `IdleChecker.shouldSleep()` awake early-exit active (`((tickCount + id) & 15) == 0`).
  - Deferred push handling in `LivingEntityMixin.pushEntities()` active for sleeping entities (`ktf$wasSleeping == true`).
  - Staggered entity cramming check (`& 15 == 0`) active.

---

## 5. Benchmark Scenarios

### Scenario A — Dense Passive Population (250 Cows in Pen)
- **Geometry:** 16x16 glass enclosure centered at `[0, 65, 0]`.
- **Entities:** 250 adult cows (`Age: 0`, `PersistenceRequired: 1b`).
- **Objective:** Measure sleeping ratio, push latency reduction, and MSPT improvement under high-density collision pressure.

### Scenario B — Mixed Entity Population (200 Mixed Mobs)
- **Geometry:** 24x24 pasture centered at `[0, 65, 36]`.
- **Entities:** 
  - 40 cows (passive, sleep-eligible)
  - 40 sheep (passive, sleep-eligible)
  - 40 pigs (passive, sleep-eligible)
  - 40 chickens (passive, sleep-eligible)
  - 40 villagers (AI active, blacklisted from sleep)
- **Objective:** Measure performance impact on realistic farms containing both sleeping and awake entities concurrently; verify that non-sleeping entities cause no regressions.

### Scenario C — Control Scenario (100 Scattered Wandering Cows)
- **Geometry:** Large open field `[-48, -48]` to `[48, 48]`.
- **Entities:** 100 adult cows scattered across the terrain.
- **Objective:** Cows wander continuously with active navigation (`RandomStrollGoal`), yielding a 0% sleep rate. Verifies that the optimization introduces negligible overhead when mobs cannot sleep.

---

## 6. Measurement Protocol and Statistical Rigor

1. **Replications:** Exactly **5 independent replications** per configuration per scenario (10 runs per scenario, 30 runs total).
2. **Execution Order:** Alternating A/B order to eliminate systematic temporal bias:
   $$\text{A}_1 \rightarrow \text{B}_1 \rightarrow \text{A}_2 \rightarrow \text{B}_2 \rightarrow \text{A}_3 \rightarrow \text{B}_3 \rightarrow \text{A}_4 \rightarrow \text{B}_4 \rightarrow \text{A}_5 \rightarrow \text{B}_5$$
3. **JIT Warmup:** 60-second / 1,200-tick JIT C2 warmup prior to recording each scenario.
4. **Recording Duration:** 50 seconds (~1,000 recorded ticks) per replication.
5. **State Recovery:** Clean entity purge (`kill @e[type=!player]`) and deterministic respawn between each scenario.

---

## 7. Tracked Metrics and Profiler Limitations

### Collected Metrics:
- **Server Tick Timing (Spark):**
  - Median MSPT (ms)
  - P95 MSPT (ms)
  - Max MSPT (ms)
  - Process CPU load (%)
- **Method-Level Nanosecond Telemetry (`KtfProfiler`):**
  - `serverAiStep()`: total duration (ms), average latency (ns), call count.
  - `pushEntities()`: total duration (ms), average latency (ns), call count.
  - `IdleChecker.shouldSleep()`: total duration (ms), average latency (ns), call count.
  - Skipped AI calls: count and percentage of total AI opportunities.
- **Entity Population Counts:** initial and post-run values.

### Documented Profiler Limitation:
- **P99 MSPT:** The installed Spark 1.10.124 server distribution reports `Tick durations (min/med/95%ile/max ms)` over the standard non-blocking `/spark health` telemetry channel. It does not expose a separate P99 percentile in that view without initiating an interactive browser sampling profile. Per Phase 7.8 guidelines, P99 is explicitly recorded as **N/A (Profiler Limitation)** rather than estimated via unsupported interpolation.

---

## 8. Pass Criteria

- **PASS:** optimization demonstrates reproducible MSPT reduction (>5%) across Scenarios A and B, with <1% overhead delta in Control Scenario C and zero gameplay regressions.
- **PASS WITH LIMITATIONS:** positive improvements observed, but individual workloads exhibit high variance.
- **INCONCLUSIVE:** measurement noise masks the delta.
- **FAIL:** performance regression detected in any scenario.
