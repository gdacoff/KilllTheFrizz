# Phase 7.9.6.9 — Controlled Benchmark Plan

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** COMPLETED (Deliverable Subphase 7.9.6.9 Plan)

---

## 1. Benchmark Objectives

Quantitatively measure the impact of **Adaptive Villager Brain Throttling** on dedicated server performance compared to the vanilla baseline (`Preset.OFF`) and isolate the villager Brain throttling effect from other optimizations.

---

## 2. Test Scenario Matrix

1. **Scenario 1: 40 Stationary Villagers in Stalls:**
   - 40 villagers in an 8x5 grid of 1x1 glass cells.
   - Velocity $\Delta v = 0$, navigation finished.
   - Expectation: $\approx 75\%$ reduction in `Brain.tick` frequency (down to 5 Hz).
2. **Scenario 2: Mixed Population of 200 Entities (Mixed):**
   - 40 villagers + 160 passive animals (40 cows, 40 sheep, 40 pigs, 40 chickens) in a shared enclosure.
   - Models a typical player survival base.
3. **Scenario 3: 40 Active Wandering Villagers (Active):**
   - 40 villagers roaming freely in a 32x32 enclosure.
   - Tests the balance between active navigation (20 Hz) and brief pauses (5 Hz).
4. **Scenario 4: Control Group of 160 Passive Animals (Control):**
   - 160 passive animals, 0 villagers.
   - Proves zero regressions and zero overhead on mobs without a Brain.

---

## 3. Measurement Protocol

- **Environment:** Dedicated NeoForge 21.1.265 server (`test-environment/server`), launched via `start_benchmark_server.bat`.
- **Warmup:** 12 seconds of active ticking prior to each measurement to stabilize HotSpot C2 JIT.
- **Measurement Window:** 200 ticks (10.0 seconds) recording nanosecond timings in `KtfProfiler` and `spark health`.
- **Sample Size & Replication:** `N=3` independent replicates per configuration (`df=2` per group) for every pair (OFF vs ON) in the Phase 7.9.6 campaign.
- **Statistical Caveat:** Due to `N=3` and Spark MSPT reporting quantization (0.1 ms resolution), runs with identical quantized medians (e.g., `1.100 ± 0.000 ms` on ON runs) exhibit zero sample variance, collapsing Welch's degrees of freedom to `df=2`; parametric p-values on quantized MSPT should therefore be interpreted cautiously.
- **Metrics Collected:**
  - Median and 95th-percentile MSPT (Spark Profiler).
  - Call counts and nanoseconds of villager `Brain.tick` (`KtfProfiler`).
  - Call counts and timings of `pushEntities` and `serverAiStep`.
