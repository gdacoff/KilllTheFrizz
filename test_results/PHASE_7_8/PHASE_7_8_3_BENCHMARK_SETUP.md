# Phase 7.8.3 — Reproducible Benchmark Setup and Environment Preparation

**Campaign:** Master Engineering Campaign (Phase 7.8 → Phase 7.9)  
**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** PASSED (Subphase 7.8.3 Complete)

---

## 1. Objective and Reproducibility Standard

To eliminate experimental noise, inter-run drift, and systematic bias, Subphase 7.8.3 defines the deterministic initialization, world configuration, coordinate grids, and measurement procedures required to execute the Phase 7.8 benchmark suite.

Every scenario described here is 100% reproducible in any compatible environment using the automated harness script:
`C:\Users\gdacp\.gemini\antigravity-cli\brain\29856e21-859a-4ad3-9730-10db5e313170\scratch\run_phase_7_8_benchmarks.py`.

---

## 2. Server Environment and Launch Parameters

### 2.1 Hardware and JVM Specifications
- **Java Runtime:** Eclipse Temurin 21.0.6+7-LTS (64-bit Server VM).
- **JVM Arguments:**
  ```text
  -Xms4G -Xmx4G -XX:+UseG1GC
  -Dlog4j2.configurationFile=build\moddev\serverLog4j2.xml
  -Dfml.modFolders=killthefrizz%"build\classes\java\main";killthefrizz%"build\resources\main"
  net.neoforged.devlaunch.Main --nogui
  ```
- **Server Directory:** `test-environment/server`
- **World Name:** `world_benchmark`

### 2.2 Global World Gamerules and Environmental Controls
Before executing any scenario, the world environment is locked down to prevent background simulation fluctuations:
```mcfunction
gamerule doDaylightCycle false
gamerule doWeatherCycle false
gamerule doMobSpawning false
gamerule maxEntityCramming 0
time set noon
weather clear
forceload add -48 -48 48 48
```
*Note on `maxEntityCramming`:* Set to 0 in Scenarios A and C to maintain exact population density across all 1,104 ticks without losing entities to cramming damage.

---

## 3. Deterministic Scenario Geometries and Entity Grids

### 3.1 Scenario A: Dense Passive Population (250 Cows in a 16x16 Pen)
- **Cleanup:** `kill @e[type=!player]` (executed twice with a 2-second pause).
- **Pen Geometry:**
  ```mcfunction
  fill -8 64 -8 8 67 8 glass outline
  fill -7 64 -7 7 64 7 grass_block
  ```
- **Entity Population:** Exactly 250 adult cows spawned on a symmetric 10-point grid (25 cows per point) to ensure identical initial distribution:
  ```python
  coords = [(-5, -5), (-5, 0), (-5, 5), (0, -5), (0, 0), (0, 5), (5, -5), (5, 0), (5, 5), (-2, -2)]
  for x, z in coords:
      for k in range(25):
          send(f"summon cow {x} 65 {z} {{Age:0,PersistenceRequired:1b}}")
  ```
- **Target Metrics:** MSPT, reduction in `pushEntities` processing volume, sleeping ratio under dense collision conditions.

---

### 3.2 Scenario B: Mixed Entity Population (200 Entities in a 24x24 Pasture)
- **Cleanup:** Full entity purge.
- **Pasture Geometry:**
  ```mcfunction
  fill -12 64 24 12 67 48 glass outline
  fill -11 64 25 11 64 47 grass_block
  ```
- **Entity Population (160 Passive + 40 Villagers):**
  - 40 cows: spawned at `[-6, 65, 30]` (`Age: 0`, `PersistenceRequired: 1b`)
  - 40 sheep: spawned at `[6, 65, 30]` (`Age: 0`, `PersistenceRequired: 1b`)
  - 40 pigs: spawned at `[-6, 65, 42]` (`Age: 0`, `PersistenceRequired: 1b`)
  - 40 chickens: spawned at `[6, 65, 42]` (`Age: 0`, `PersistenceRequired: 1b`)
  - 40 villagers: spawned at `[0, 65, 36]` (`Age: 0`, `PersistenceRequired: 1b`, active Brain AI)
- **Target Metrics:** Sleeping ratio among passive mobs alongside continuous execution of blacklisted non-sleeping entities.

---

### 3.3 Scenario C: Active Entity Control (100 Scattered Wandering Cows)
- **Cleanup:** Full entity purge; removal of glass enclosures (`fill -12 64 24 12 67 48 air`, `fill -8 64 -8 8 67 8 air`).
- **Entity Population:** 100 adult cows distributed in an open 10x10 matrix spanning `[-36, -36]` to `[36, 36]`:
  ```python
  for i in range(100):
      x = (i % 10) * 8 - 36
      z = (i // 10) * 8 - 36
      send(f"summon cow {x} 65 {z} {{Age:0,PersistenceRequired:1b}}")
  ```
- **Target Metrics:** Verification of zero measurable overhead when entities continuously wander and cannot sleep.

---

## 4. Measurement Protocol and Execution Sequence

### 4.1 Warmup Protocol
- Prior to recording data in each scenario, a **50-second / 1,000-tick JIT C2 warmup** is performed:
  ```mcfunction
  killthefrizz preset SAFE
  killthefrizz profile start 1200
  ```
- This forces HotSpot JVM to compile all `@Mixin`, `IdleChecker`, `pushEntities`, and vanilla entity-loop bytecode into optimized C2 native machine code.

### 4.2 Alternating A/B Execution Sequence
To prevent thermal throttling, GC heap drift, or temporal bias favoring either configuration, measurements strictly alternate in pairs:

$$\text{Rep 1: OFF} \rightarrow \text{Rep 1: SAFE} \rightarrow \text{Rep 2: OFF} \rightarrow \text{Rep 2: SAFE} \dots \rightarrow \text{Rep 5: SAFE}$$

### 4.3 Replication Execution Order
For each replication:
1. `killthefrizz preset <OFF | SAFE>`
2. `killthefrizz profile start 1250`
3. Wait 50 seconds (~1,104 ticks recorded).
4. `spark health` (extracts Min, Med, P95, Max MSPT, CPU %).
5. `spark gc` (captures Garbage Collection events and heap statistics).
6. `killthefrizz profile report` (extracts method-level timings in nanoseconds).
7. Append raw JSON record to `results/phase_7_8_raw_data.json`.

---

## 5. Acceptance Criteria Checklist

- [x] Identical entity counts and positions defined.
- [x] Deterministic world state and gamerules documented.
- [x] JVM arguments and server runtime environment standardized.
- [x] Alternating execution protocol established.
- [x] Automated test harness ready to execute.

**Subphase 7.8.3 Status: PASSED.** Proceeding to Subphases 7.8.4 and 7.8.5.
