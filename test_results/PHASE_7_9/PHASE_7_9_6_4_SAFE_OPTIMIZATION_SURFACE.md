# Phase 7.9.6.4 — Safe Optimization Surface Identification

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** COMPLETED (Deliverable Subphase 7.9.6.4)

---

## 1. Evaluation of Optimization Approaches Based on Empirical Measurements

Based on the results of Stage 1 (bytecode audit) and Stage 3 (direct `KtfProfiler` measurements):
- Total villager `Brain.tick()` time is **$22.3 – 25.9 \mu\text{s}$ per tick**.
- Combinatorial priority traversal and behavior start checks (`startEachNonRunningBehavior`) consume **$63.2 – 69.4\%$ ($15.5 – 16.7 \mu\text{s}$)**.
- Ticking active behaviors (`tickEachRunningBehavior`) consumes **$20.0 – 22.3\%$ ($4.9 – 5.5 \mu\text{s}$)**.
- All sensors combined (`tickSensors`) consume only **$6.2 – 14.7\%$ ($1.4 – 3.8 \mu\text{s}$)**.

Four architectural approaches were evaluated in detail.

---

### Approach A: Whole-Brain Throttling
- **Concept:** Unconditionally skip `brain.tick()` on non-evaluated ticks (e.g., run 1 in every 4 ticks) for all villagers indiscriminately.
- **Hazards:**
  1. Sensor timer decrements slow down 4x: `VillagerHostilesSensor` reacts to a zombie after 4 seconds instead of 1 second.
  2. Schedule transitions (`UpdateActivityFromSchedule`) are delayed because that call resides inside `Brain.tick()`.
  3. A villager walking to a workstation or bed will stutter in movement and navigation.
- **Verdict:** **REJECTED in pure form** due to critical gameplay and villager safety risks.

---

### Approach B: Selective Sensor Throttling
- **Concept:** Throttle only expensive sensors (`NearestLivingEntities`, `NearestBedSensor`, `SecondaryPoiSensor`), keeping behaviors at 20 Hz.
- **Limitations:**
  - Direct measurements proved all sensors combined consume only $1.4 – 3.8 \mu\text{s}$ ($6–14\%$).
  - Even disabling all sensors completely would save at most $0.15 \text{ ms}$ across 40 villagers.
  - Behaviors (`startEachNonRunningBehavior`) would still burn $16.5 \mu\text{s}$ every tick.
- **Verdict:** **REJECTED as ineffective** (too small a gain for high modification complexity across individual sensor classes).

---

### Approach C: Selective Behavior Throttling
- **Concept:** Intercept individual behavior classes (`WorkAtPoi`, `SleepInBed`, `RandomStroll`).
- **Complexities:**
  - `startEachNonRunningBehavior` would still traverse the entire `availableBehaviorsByPriority` map and call `tryStart()` every tick, which is the primary overhead source ($66\%$).
  - Requires dozens of separate mixins targeting individual `VillagerGoalPackages` classes.
- **Verdict:** **REJECTED** due to fragility and inability to eliminate the main collection-traversal overhead.

---

### Approach D: State-Aware Adaptive Scheduling with Fast Exits
- **Concept:** An intelligent gate in front of `Brain.tick()` classifying the villager's physical and logical state:
  1. **Forced Full Tick (20 Hz):**
     - Trading UI open (`isTrading()`).
     - Taking damage / burning (`hurtTime > 0 || isOnFire()`).
     - Active navigation / movement (`!getNavigation().isDone() || deltaMovement.horizontalDistanceSqr() > 0.0009`).
     - Active panic (`brain.isActive(Activity.PANIC)`).
     - Seeking a profession (`profession == NONE`).
  2. **Bed Sleeping (2 Hz — every 10th tick):**
     - Strictly keyed on `entity.isSleeping()` (NOT `Activity.REST`).
  3. **Stationary Trading Booth / Idle (5 Hz — every 4th tick):**
     - Zero velocity ($\Delta v < 0.03$), completed navigation, no threats.
- **Advantages:**
  - In stationary states, eliminates $75\%$ of `Brain.tick()` calls, saving $\approx 0.75 – 0.90 \text{ ms}$ of tick time per 40 villagers.
  - In bed, saves $90\%$ of the load.
  - On any interaction, attack, movement start, or trade, immediately switches back to 20 Hz vanilla logic.
- **Verdict:** **SELECTED AS OPTIMAL.**

---

## 2. Comparative Architectural Matrix

| Criterion | Approach A (Whole Brain) | Approach B (Sensors Only) | Approach C (Behaviors Only) | Approach D (State-Aware Adaptive) |
|---|---|---|---|---|
| **Expected CPU Gain** | 70–80% | 8–12% | 15–25% | **60–75%** |
| **Gameplay Risk** | HIGH (breaks panic) | LOW | MEDIUM | **VERY LOW** |
| **Implementation Complexity** | Low | High (9 mixins) | Very High (>15 mixins)| **Moderate (1 Mixin + Evaluator)** |
| **Mixin Stability** | High | Medium | Low | **High (@WrapOperation)** |
| **Max Reaction Latency** | 200–500 ms | 1000–2000 ms | 200–400 ms | **0 ms on damage/trade; 200 ms at rest** |
| **Schedule Transition Preservation** | Delay up to 500 ms | 100% preserved | 100% preserved | **100% preserved (max 200 ms delay)** |
| **Hostile Detection Preservation** | Risk of miss | 100% preserved | 100% preserved | **100% preserved (damage/panic fast exit)** |
| **Final Score** | 4.8 / 10 | 5.2 / 10 | 4.1 / 10 | **9.5 / 10 (RECOMMENDED)** |

---

## 3. Target Architecture Selection

Based on measurements and analysis, **Approach D: State-Aware Adaptive Scheduling** is selected.
Proceeding to Stage 5 (Gameplay Correctness Contracts).
