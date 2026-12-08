# Phase 7.9.7.5 — Controlled Benchmark Protocol & Execution Plan

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target:** Statistical validation of hardened `VillagerBrainThrottler` (OFF vs SAFE)  
**Status:** ACTIVE EXECUTION

---

## 1. Objective & Scientific Hypotheses

The objective of Phase 7.9.7.5 is to execute a statistically controlled, reproducible benchmark comparing vanilla unthrottled Brain execution (**OFF**) against hardened **SAFE** preset execution (`villagerStallInterval = 4`, `villagerBedInterval = 10` with time compensation).

### Key Hypotheses:
1. **Call Count Reduction ($H_1$):** Stationary villagers in stalls will exhibit an exact reduction in `Brain.tick` calls of approximately $\approx 75\%$ (from 20 Hz to 5 Hz), with the remaining 25% executing in staggered modulo-aligned phases.
2. **Brain Execution Time Reduction ($H_2$):** Measured cumulative Brain processing time will decrease by $\approx 25–40\%$ due to residual work performed on active ticks.
3. **Server MSPT Reduction ($H_3$):** Median server MSPT will measurably drop in villager-dense workloads (Scenarios 1, 2, and 5).
4. **Control Overhead Neutrality ($H_4$):** In pure livestock workloads (Scenario 4, Control), `VillagerBrainThrottler` introduces no measurable MSPT or CPU overhead.

---

## 2. Experimental Testbed & Controlled Environment

To prevent result distortion from environmental noise, thermal throttling, and GC artifacts, all tests strictly enforce the following controls:

| Factor | Fixed Value | Rationale |
|---|---|---|
| **JVM Runtime** | OpenJDK 64-Bit Server VM Temurin-21.0.6+7 | Official Java 21 build supported by NeoForge |
| **Heap Allocation** | `-Xms4G -Xmx4G -XX:+UseG1GC` | Fixed min/max heap prevents heap-resizing pauses |
| **World Save** | `world_benchmark` (isolated flat world) | Eliminates terrain generation and block updates |
| **Gamerules** | `doDaylightCycle false`, `doWeatherCycle false` | Freezes environmental lighting and weather changes |
| **Server Tick Phase** | Midday (`time set 2000`) | Standard village workday activity state |
| **JVM Warmup** | 8.0 seconds per replicate | Allows HotSpot C2 compiler to stabilize hot paths |
| **Measurement Window** | 150 recorded game ticks (7.5 seconds) | High-resolution tick duration sampling via Spark and KtfProfiler |

---

## 3. Benchmark Scenario Matrix

Tests execute across 5 distinct entity topologies:

1. **Scenario 1 (`Scenario_1_Stall_40`): 40 Stationary Villagers in Stalls**
   - 40 adult armorers in individual 1x1 pens.
   - Baseline test for stationary stall throttling.
2. **Scenario 2 (`Scenario_2_Mixed_200`): Mixed Population (40 Villagers + 160 Passive Animals)**
   - 40 villagers + 40 cows + 40 sheep + 40 pigs + 40 chickens.
   - Evaluates multi-system interaction between `VillagerBrainThrottler` and `SleepingEntities`.
3. **Scenario 3 (`Scenario_3_Active_40`): 40 Active Wandering Villagers**
   - 40 adult villagers roaming freely across open terrain.
   - Evaluates dynamic velocity-based fast-path bypass.
4. **Scenario 4 (`Scenario_4_Control_160`): Control of 160 Passive Animals**
   - 40 cows + 40 sheep + 40 pigs + 40 chickens (0 villagers).
   - Confirms villager throttling hooks add zero overhead when no villagers are present.
5. **Scenario 5 (`Scenario_5_Village_Workload`): 40 Villagers with Workstations**
   - 40 adult librarians paired with 40 lecterns.
   - Simulates active production trading halls and village economies.

---

## 4. Alternating Replicate Protocol

To eliminate time-correlated drift (e.g., cumulative heap fragmentation, OS background activity):
- **Replicate 1:** OFF $\to$ SAFE
- **Replicate 2:** SAFE $\to$ OFF
- **Replicate 3:** OFF $\to$ SAFE

Between every run:
- All non-player entities are cleared (`kill @e[type=!minecraft:player]`).
- Player is teleported to origin `(0, 63, 0)`.
- JVM warms up for 8 seconds prior to activating the profiler.

---

## 5. Statistical Methodology

For each scenario and configuration:
- Sample mean ($\bar{x}$) and sample standard deviation ($s$).
- Median and 95th percentile ($P_{95}$) MSPT.
- Two-sample Welch's $t$-test (two-tailed, unequal variances):
  $$t = \frac{\bar{x}_1 - \bar{x}_2}{\sqrt{\frac{s_1^2}{n_1} + \frac{s_2^2}{n_2}}}$$
- Percentage change:
  $$\Delta\% = \frac{\bar{x}_{\text{SAFE}} - \bar{x}_{\text{OFF}}}{\bar{x}_{\text{OFF}}} \times 100\%$$
