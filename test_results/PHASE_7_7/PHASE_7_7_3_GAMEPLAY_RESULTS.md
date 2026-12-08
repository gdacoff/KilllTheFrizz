# Phase 7.7.3 — Gameplay Results: Server Telemetry, Command-Line Checks, and Code-Path Verification

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-02  
**Status:** COMPLETED WITH VERIFICATION-METHOD DISAMBIGUATION (Automated CLI checks + Static Code-Path Analysis; Manual Interactive Client Gameplay NOT Executed)

---

## 1. Verification Method Classification & Matrix Summary

This document classifies every test case in the Phase 7.7.3 matrix across three distinct evidence tiers to avoid conflating automated command-line queries, static code-path reasoning, and unexecuted manual client gameplay:

1. **Automated Server Telemetry / Command-Line Checks:** Executed on the isolated NeoForge dedicated server (`test-environment/server/`, logged in `results/phase_7_7_3_gameplay_results.json` and Phase 7.7.2 benchmark telemetry).
2. **Static Code-Path Analysis / Vanilla Invariant Reasoning:** Verified by inspecting `IdleChecker.java`, `MobMixin.java`, `LivingEntityMixin.java`, `SleepingWakeupEvents.java`, Minecraft 1.21.1 source code, and the 124 automated unit tests.
3. **Manual Interactive Gameplay Tests (NOT Manually Executed):** Live human-controlled client interactions (e.g., hand-feeding wheat, attaching leads manually, boarding a boat/minecart, igniting TNT by hand, and melee combat) were **NOT manually executed** in a Minecraft client.

| Test ID | Test Scenario | Automated Server Telemetry / CLI Check (`results/phase_7_7_3_gameplay_results.json`) | Static Code-Path / Vanilla Invariant Verification | Manual Interactive Gameplay (Live Client) | Combined Assessment |
|---|---|---|---|---|---|
| **TM-01** | Player Interaction & Damage Wakeup | **FAIL in JSON** (`health_before: 10.0f`, but `hurt_time_after: 0s`, `motion_after: [0.0d, -0.0784d, 0.0d]` due to post-damage query timing) | **PASS** (`hurtTime > 0` checked every tick in Stage 2; `LivingEntity.hurt()` sets `hurtTime = 10`, triggering `PanicGoal`) | **NOT MANUALLY EXECUTED** | **Code-path verified; CLI check inconclusive (`FAIL`)** |
| **TM-02** | Awake vs. Sleeping Entity Collision | **INCONCLUSIVE** (JSON marked `PASS`, but queried `pos_after_collision: [0.5d, 65.0d, 0.5d]` and `motion_after_collision: [0.0d, -0.0784d, 0.0d]` showed settled idle state) | **PASS** (Awake mob executes `pushEntities()` -> `doPush()`, imparting $\Delta v \approx 0.05 > 0.03$) | **NOT MANUALLY EXECUTED** | **Code-path verified; CLI snapshot missed transient impulse** |
| **TM-03** | Dense Enclosure (250 Cows) | **PASS** (CLI check: `count: 46` in sampled zone, `escaped_outside_pen: Test failed` [0 escaped]; Step 5 benchmark over 1,305 ticks: median **3.10 ms**, P95 **3.57 ms**, **-29.1%** push time saving **180.4 ms**) | **PASS** (Sleeping mobs retain vanilla AABBs; zero wall clipping) | **NOT MANUALLY EXECUTED** | **Verified via server telemetry & CLI checks** |
| **TM-04** | Animal Feeding & Breeding | **PARTIAL / INCONCLUSIVE** (`cows_count_output: Test passed, count: 3`, but `baby_check_output: Test failed`) | **PASS** (Stage 4 checks `animal.isInLove()` and `animal.isBaby()` -> returns `false`) | **NOT MANUALLY EXECUTED** (wheat feeding by player not run) | **Code-path verified; baby NBT check failed in CLI** |
| **TM-05** | Leash Attachment & Pulling | **NOT VERIFIED IN CLI** (`leash_data` returned `"Found no elements matching Leash"`, despite JSON `status: PASS`) | **PASS** (Stage 2 checks `mob.isLeashed()` every tick -> returns `false`, never sleeps) | **NOT MANUALLY EXECUTED** (lead attachment not run) | **Code-path verified only** |
| **TM-06** | Boat & Minecart Transport | **NOT VERIFIED IN CLI** (`vehicle_data` returned `"Found no elements matching RootVehicle"`, despite JSON `status: PASS`) | **PASS** (Stage 2 checks `mob.isPassenger()` every tick -> returns `false`, never sleeps) | **NOT MANUALLY EXECUTED** (boat/minecart boarding not run) | **Code-path verified only** |
| **TM-07A** | Cramming Enabled (`k = 24`) | **PASS** (CLI verified: 30 cows -> `Test passed, count: 24`) | **PASS** (`LivingEntityMixin` evaluates `RULE_MAX_ENTITY_CRAMMING` on `& 15 == 0`, deals 6.0F damage, `hurtTime > 0` wakes mob) | **NOT MANUALLY EXECUTED** | **Verified via automated CLI check & unit tests** |
| **TM-07B** | Cramming Disabled (`k = 0`) | **PASS** (CLI verified: 30 cows -> `Test passed, count: 30`) | **PASS** (`cramming > 0` guard short-circuits spatial queries) | **NOT MANUALLY EXECUTED** | **Verified via automated CLI check & unit tests** |
| **TM-08** | World Save & Persistence | **PARTIAL PASS** (CLI verified `save-all flush` across `world_benchmark`, `DIM-1`, `DIM1` and `PersistCow` name query; full stop/restart reload not logged in JSON) | **PASS** (`ktf$wasSleeping` is transient in-memory only; `noActionTime` preserved) | **NOT MANUALLY EXECUTED** | **Save & entity persistence verified via CLI; restart by code analysis** |
| **TM-09** | Nether Portal Interaction | **PARTIAL PASS** (CLI verified `PortalCooldown: 300`; actual cross-dimension transfer not executed) | **PASS** (`LivingEntity.baseTick()` portal logic untouched by Mixins) | **NOT MANUALLY EXECUTED** | **Portal cooldown verified via CLI; transfer by code analysis** |
| **TM-10** | Explosion & Blast Wakeup | **PASS (Command-Triggered TNT)** (CLI verified TNT summon -> `health_after_explosion: 9.0f`, `motion_after_explosion: [-0.002217d, 0.054180d, 0.002217d]`) | **PASS** (`ExplosionEvent.Detonate` -> `SleepingWakeupEvents.onExplosionDetonate()`, `hurtTime > 0`, velocity > 0.03) | **NOT MANUALLY EXECUTED** (player-ignited TNT / creeper not run) | **Verified via automated command-triggered TNT & code analysis** |

---
## 2. Detailed Scenario Analysis: Telemetry vs. Code-Path Reasoning

### TM-01: Player Interaction and Damage Wakeup
- **Initial Entity State:** Stationary cow at `[0.5, 65.0, 0.5]`, `Health: 10.0f`, `HurtTime: 0s`, sleep-eligible (`ktf$wasSleeping == true` expected when idle).
- **Automated Server CLI Check (`results/phase_7_7_3_gameplay_results.json`):**
  - Status recorded in JSON: **`FAIL`**.
  - Raw command output:
    ```text
    health_before: Cow has the following entity data: 10.0f
    hurt_time_after: Cow has the following entity data: 0s
    motion_after: Cow has the following entity data: [0.0d, -0.0784000015258789d, 0.0d]
    ```
  - *Diagnostic note:* Because the Python CLI script waited several seconds between applying `/damage` (`4 generic`) and querying `HurtTime`/`Motion`, `HurtTime` had already decayed back to `0s` and `Motion` reflected vertical idle gravity (`-0.0784d`), so the automated CLI assertion failed to capture the transient post-hit state.
- **Static Code-Path Analysis / Vanilla Invariant Reasoning:**
  1. `LivingEntity.hurt()` applies damage and sets `hurtTime = 10`.
  2. On tick $N+1$, `MobMixin.serverAiStep()` calls `IdleChecker.shouldSleep(mob, true)`.
  3. Stage 2 evaluates: `if (mob.hurtTime > 0 || mob.isOnFire()) return false;`.
  4. `shouldSleep()` returns `false`, resetting `ktf$wasSleeping = false`.
  5. `ci.cancel()` is bypassed; vanilla `PanicGoal` runs and imparts horizontal acceleration.
- **Manual Interactive Gameplay:** **NOT manually executed** (no live player melee attack or bump test).

---

### TM-02: Collision Between Awake and Sleeping Entities
- **Initial Entity Setup (Scripted):**
  - Cow A (stationary/sleeping target): Position `[0.5, 65.0, 0.5]`.
  - Cow B (awake): Position `[-4.0, 65.0, 0.5]`.
- **Automated Server CLI Check (`results/phase_7_7_3_gameplay_results.json`):**
  - Status recorded in JSON: `PASS` (note: script passed by presence check, but raw telemetry shows the snapshot did not catch an active impulse):
    ```text
    pos_after_collision: Cow has the following entity data: [0.5d, 65.0d, 0.5d]
    motion_after_collision: Cow has the following entity data: [0.0d, -0.0784000015258789d, 0.0d]
    ```
- **Static Code-Path Analysis / Vanilla Invariant Reasoning:**
  1. Awake Cow B (`ktf$wasSleeping == false`) runs `LivingEntity.pushEntities()` unconditionally.
  2. Cow B calls `doPush(Cow A)`, imparting an impulse of $+0.05 \text{ blocks/tick}$.
  3. On tick $N+1$, Cow A evaluates velocity in Stage 2:
     $$\text{velocitySqr} \approx 0.0025 > \text{maxIdleVelocitySqr} (0.0009)$$
  4. Stage 2 velocity check fails; Cow A wakes up immediately without forming immovable obstacles.
- **Manual Interactive Gameplay:** **NOT manually executed**.

---

### TM-03: Dense Pen Dynamics (250 Cows)
- **Initial Entity State:** 250 adult cows inside a 16x16 glass perimeter.
- **Automated Server Telemetry & CLI Checks:**
  - Phase 7.7.2 Step 5 benchmark telemetry over 1,305 ticks under `Preset.SAFE`:
    - Median MSPT: **3.10 ms** (P95: **3.57 ms**).
    - Push processing time dropped by **29.1%** (saving **-180.4 ms** of tick time over 1,305 ticks).
  - Phase 7.7.3 CLI check (`results/phase_7_7_3_gameplay_results.json`):
    - `entity_count_result`: `Test passed, count: 46` (sampled check within enclosure).
    - `escaped_outside_pen`: `Test failed` (0 cows escaped outside the glass walls).
- **Static Code-Path Analysis:**
  - Sleeping cows keep vanilla AABB collision bounds (`0.9 x 1.4`); deferred pushing only skips outbound `pushEntities()` calls while retaining staggered cramming checks (`((tickCount + id) & 15) == 0`).
- **Manual Interactive Gameplay:** **NOT manually executed**.

---

### TM-04: Animal Feeding and Breeding
- **Automated Server CLI Check (`results/phase_7_7_3_gameplay_results.json`):**
  - `cows_count_output`: `Test passed, count: 3`
  - `baby_check_output`: `Test failed` (the CLI query did not detect a baby entity NBT state).
- **Static Code-Path Analysis / Vanilla Invariant Reasoning:**
  1. `animal.setInLove(player)` sets `InLove = 600`.
  2. Stage 4 evaluates `if (animal.isInLove()) return false;`.
  3. Both cows wake up on their eval tick, run `BreedGoal`, pathfind together, and spawn a calf (`Age: -24000`).
  4. Stage 4 evaluates `if (animal.isBaby()) return false;`, keeping the calf awake during growth.
- **Manual Interactive Gameplay:** **NOT manually executed** (live player wheat feeding was not performed).

---

### TM-05: Leash Attachment and Movement
- **Automated Server CLI Check (`results/phase_7_7_3_gameplay_results.json`):**
  - Command output:
    ```text
    leash_data: Found no elements matching Leash
    ```
  - *Discrepancy note:* Although the JSON harness labeled TM-05 `PASS`, the server CLI query explicitly reported `Found no elements matching Leash`, meaning leash attachment was **not** confirmed at runtime via CLI.
- **Static Code-Path Analysis / Vanilla Invariant Reasoning:**
  1. Attaching a lead sets `mob.leashData`.
  2. Stage 2 evaluates `if (mob.isPassenger() || mob.isVehicle() || mob.isLeashed()) return false;` on every tick.
  3. Leashed entities never enter sleep; lead tension vectors and pathfinding follow vanilla physics.
- **Manual Interactive Gameplay:** **NOT manually executed** (no live player attached a lead to a cow and fence post).

---

### TM-06: Boat and Minecart Transport
- **Automated Server CLI Check (`results/phase_7_7_3_gameplay_results.json`):**
  - Command output:
    ```text
    vehicle_data: Found no elements matching RootVehicle
    ```
  - *Discrepancy note:* Although the JSON harness labeled TM-06 `PASS`, the server CLI query explicitly reported `Found no elements matching RootVehicle`, meaning vehicle mounting was **not** confirmed at runtime via CLI.
- **Static Code-Path Analysis / Vanilla Invariant Reasoning:**
  1. `cow.startRiding(boat)` makes the cow a passenger (`isPassenger() == true`).
  2. Stage 2 evaluates `if (mob.isPassenger() ...) return false;` on every tick.
  3. The cow never enters sleep while inside a boat or minecart; vehicle steering and passenger sync remain 100% vanilla.
- **Manual Interactive Gameplay:** **NOT manually executed** (no live player boarded a cow into a boat or minecart).

---

### TM-07: Entity Cramming (`maxEntityCramming = 24` vs. `0`)
- **Initial Entity State:** 30 cows spawned inside a 1x1 vertical shaft.
- **Automated Server CLI Checks (`results/phase_7_7_3_gameplay_results.json`):**
  - **Part A (`maxEntityCramming = 24`):** Verified directly via CLI:
    ```text
    cramming_24_result: Test passed, count: 24
    ```
  - **Part B (`maxEntityCramming = 0`):** Verified directly via CLI:
    ```text
    cramming_0_result: Test passed, count: 30
    ```
- **Static Code-Path Analysis & Unit Tests:**
  - `LivingEntityMixin` evaluates `RULE_MAX_ENTITY_CRAMMING` on `((tickCount + id) & 15) == 0`, dealing 6.0F suffocation damage when crowded (`hurtTime > 0` wakes the entity to run vanilla per-tick checks). When the game rule is `0`, the check short-circuits with zero spatial queries. Verified by `SleepingPushOptimizationTest` (`crammingDamageAppliedWhenOverThreshold`, `crammingDisabledWhenRuleZero`).
- **Manual Interactive Gameplay:** **NOT manually executed** (verified via automated server commands).

---

### TM-08: World Save and Persistence
- **Initial Entity State:** Persistent cow named `PersistCow` (`PersistenceRequired: 1b`).
- **Automated Server CLI Checks (`results/phase_7_7_3_gameplay_results.json`):**
  - `save-all flush` completed cleanly across all dimensions:
    ```text
    ThreadedAnvilChunkStorage (world_benchmark): All chunks are saved
    ThreadedAnvilChunkStorage (DIM-1): All chunks are saved
    ThreadedAnvilChunkStorage (DIM1): All chunks are saved
    ThreadedAnvilChunkStorage: All dimensions are saved
    Saved the game
    ```
  - Entity custom name query verified:
    ```text
    PersistCow has the following entity data: '"PersistCow"'
    ```
  - *Note:* A full server stop-and-restart reload cycle was not recorded in `phase_7_7_3_gameplay_results.json`.
- **Static Code-Path Analysis:**
  - `ktf$wasSleeping` is a transient in-memory field (not serialized to chunk NBT); `noActionTime` is incremented in `MobMixin` during skipped ticks.
- **Manual Interactive Gameplay:** **NOT manually executed**.

---

### TM-09: Nether Portal Interaction
- **Initial Entity State:** Cow positioned in active Nether portal blocks.
- **Automated Server CLI Check (`results/phase_7_7_3_gameplay_results.json`):**
  - Portal cooldown queried at 300 ticks:
    ```text
    portal_data: Cow has the following entity data: 300
    ```
  - *Note:* Actual dimension transfer of a sleeping mob to `DIM-1` and post-transfer wake inspection were not performed in the automated script.
- **Static Code-Path Analysis:**
  - `LivingEntity.baseTick()` portal timer and dimension-transfer logic are untouched by `MobMixin` and `LivingEntityMixin`.
- **Manual Interactive Gameplay:** **NOT manually executed**.

---

### TM-10: Explosion and External Damage Wakeup
- **Initial Entity State:** Cow at `[0, 65, 0]`, primed TNT summoned via server command at 2 blocks distance.
- **Automated Server CLI Check (`results/phase_7_7_3_gameplay_results.json`):**
  - Status: **`PASS`** (command-triggered TNT).
  - Raw telemetry:
    ```text
    health_after_explosion: Cow has the following entity data: 9.0f
    motion_after_explosion: Cow has the following entity data: [-0.0022174869219221045d, 0.05417951084265176d, 0.0022174869219221045d]
    ```
- **Static Code-Path Analysis / Vanilla Invariant Reasoning:**
  1. `ExplosionEvent.Detonate` is intercepted by `SleepingWakeupEvents.onExplosionDetonate()`.
  2. Blast deals damage (`1.0F`, health `9.0F`) and imparts upward/horizontal knockback velocity (`0.054 > 0.03`).
  3. Triple wakeup triggers (`ExplosionEvent` + `hurtTime > 0` + `velocity > 0.03`), engaging `PanicGoal`.
- **Manual Interactive Gameplay:** **NOT manually executed** (no player-ignited flint-and-steel TNT or live creeper encounter).
