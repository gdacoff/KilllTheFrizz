# Phase 7.4 — Scientific Benchmarking Methodology and Metric Design

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 / NeoForge 21.1.265 / Java 21  
**Standards:** `mc-benchmark-integrity`, `jvm-perf-engineering`  

Strict instrumental profiling protocol for the Phase 7.4 architecture. Using theoretical coefficients as proof of performance is prohibited.

---

## 1. Metric Model and Calculation Formulas

Instead of heuristically multiplying by `0.08 ms`, direct hardware and statistical metrics are introduced:

### 1. Net CPU Time per Entity ($T_{\text{entity}}$)
Measured via Java Flight Recorder (JFR) or Spark Async-Profiler call stacks:
$$T_{\text{entity}} = \frac{\sum T(\text{ServerLevel.tickEntities})}{N_{\text{entities}} \times N_{\text{ticks}}}$$
- **Unit:** Microseconds ($\mu\text{s}$) per entity per tick.
- **Target:** Reduce $T_{\text{cow}}$ from the current ~45–60 $\mu\text{s}$ to < 15 $\mu\text{s}$ in an overcrowded pen.

### 2. Sleep Efficiency Ratio ($\eta_{\text{sleep}}$)
Ratio of actually avoided computation to sleep manager overhead:
$$\eta_{\text{sleep}} = \frac{T_{\text{saved\_compute}}}{T_{\text{sleep\_check\_overhead}}}$$
- If $\eta \le 1.0$, the sleep manager spends more CPU cycles checking conditions than it saves (the Phase 7.1 situation on cows).
- Phase 7.4 target: $\eta \ge 5.0$.

### 3. Tick Latency Distribution (MSPT Quantiles)
- **Mean MSPT:** Baseline average value.
- **P50 (Median):** Typical server behavior.
- **P95 (95th percentile):** Latency under load.
- **P99 (99th percentile):** Worst tick spikes (GC pauses, path recomputation).

---

## 2. Three Reference Test Stands

To objectively evaluate each subsystem, measurements are conducted on three isolated test stands:

```text
+---------------------------------------------------------------------------------+
|                                   TEST STANDS                                   |
+-----------------------------------+---------------------------------------------+
| Stand 1: Dense Animal Farm        | 250-500 cows in a 16x16 pen                 |
| (Focus: Physics Sleep & Push)     | Goal: cut MSPT from 18-22 ms to 6-8 ms      |
+-----------------------------------+---------------------------------------------+
| Stand 2: Trading Village Hall     | 60-100 villagers with workstations & beds   |
| (Focus: Brain AI & POI Sensors)   | Goal: cut pathfinding and save >5ms         |
+-----------------------------------+---------------------------------------------+
| Stand 3: Open World Wilderness    | 300 distributed zombies/skeletons in chunks |
| (Focus: Goal AI & Despawn Guard)  | Goal: stable despawning without memory leaks|
+-----------------------------------+---------------------------------------------+
```

### Stand 1: Animal Pen (250 Cows)
- **Setup:** 16x16 cube, 250 cows on flat ground.
- **What is measured:**
  1. Number of `pushEntities()` calls (before and after mutual damping).
  2. Frequency of idle `move()` calls with a zero movement vector.
  3. Percentage of cows in sustained sleep (target: move from 25% to >90%).
  4. MSPT Mean and P95.

### Stand 2: Villager Trading Hall (80 Villagers)
- **Setup:** Trading hall with 80 enclosed stalls containing workstations (Lecterns) and beds.
- **What is measured:**
  1. Number of `PoiManager.findAllWithType()` calls per minute.
  2. Share of `villagerBrain` time in Spark flame graph (must drop by 70%+ when no players are nearby).
  3. Preserved trading responsiveness when a player approaches (UI open delay < 1 tick).

### Stand 3: Open World (300 Mobs)
- **Setup:** Superflat world, night, 300 zombies/skeletons at 35–100 blocks distance.
- **What is measured:**
  1. Number of `Mob.serverAiStep()` calls.
  2. `noActionTime` verification: all zombies must despawn normally when the player moves away.
  3. Memory overhead (Heap allocation rate, MB/sec).

---

## 3. Spark & JFR Profiling Protocol

1. **JIT C2 Warmup:** Exactly **1200 ticks (60 seconds)** under target load before starting recording.
2. **Spark CPU Sampler:**
   ```text
   /spark sampler --timeout 120 --thread *
   ```
   A 120-second measurement window ensures statistical validity even for infrequent methods.
3. **Memory and GC Measurement:**
   ```text
   /spark health --memory
   /spark gc
   ```
4. **Call-Tree Comparison:**
   In the online Spark report, specific call branches are analyzed:
   - `LivingEntity.tick()` -> `aiStep()` -> `serverAiStep()`
   - `LivingEntity.tick()` -> `aiStep()` -> `pushEntities()`
   - `LivingEntity.tick()` -> `aiStep()` -> `travel()`
   Sample percentage shares are compared across `OFF`, `Phase 7.1`, and `Phase 7.4 Redesign` modes.