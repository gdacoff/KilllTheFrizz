# Phase 7.9.6.5 — Villager Gameplay Correctness Contracts

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** COMPLETED (Deliverable Subphase 7.9.6.5)

---

## 1. Honest Engineering Principle

The goal of optimization is not to claim "100% indistinguishable vanilla behavior" while deliberately altering tick frequency, but to guarantee preservation of all vital survival gameplay mechanics and establish **strictly bounded latency** tolerances for secondary background processes.

---
## 2. 17-Contract Correctness Matrix

### Contract 1: Trading UI Responsiveness
- **Vanilla Behavior:** Player right-clicks; a menu-open packet is sent to the server; the villager turns toward the player and opens the GUI.
- **Optimized Behavior:** `isTrading()` switches the villager to 20 Hz immediately (0 ticks delay).
- **Maximum Latency:** 0 ticks (0.0 ms).
- **Pass Criterion:** Trading GUI opens instantaneously; offer list and discounts are up to date.
- **Fail Criterion:** Delayed window opening, empty offer list, or inability to click trade slots.

### Contract 2: Trade Completion & Merchant State
- **Vanilla Behavior:** Trade completes, `villagerXp` updates, trade uses decrement, and `updateMerchantTimer = 40` starts.
- **Optimized Behavior:** Logic lives outside `Brain.tick()` in `Villager.customServerAiStep()`. Executes every server tick at 20 Hz.
- **Maximum Latency:** 0 ticks.
- **Pass Criterion:** Villager gains XP and levels up upon reaching thresholds (with particle animation and regeneration).
- **Fail Criterion:** Stalled career level-up or missing celebration particles.

### Contract 3: Trade Restocking
- **Vanilla Behavior:** During `Activity.WORK`, the villager approaches its workstation. If `shouldRestock() == true`, `WorkAtPoi` calls `restock()` once every 300 ticks (15 sec).
- **Optimized Behavior:** During work hours near the workstation, `Brain.tick()` runs at 5 Hz (every 4 ticks = 200 ms). Within 1.73 blocks, `WorkAtPoi.useWorkstation()` executes.
- **Maximum Latency:** At most 4 ticks (0.2 sec) relative to the 15-second vanilla cooldown.
- **Pass Criterion:** Villager restocks offers up to 2 times per workday.
- **Fail Criterion:** Offers remain crossed out at the end of the workday.

### Contract 4: Threat Detection
- **Vanilla Behavior:** `VillagerHostilesSensor` polls a 16-block radius once every 20 ticks (`scanRate = 20`).
- **Optimized Behavior:** When a hostile is within line of sight, the villager transitions to `Activity.PANIC` or wakes to 20 Hz.
- **Maximum Latency:** 20 ticks at rest (forced hostile poll) or 0 ticks on the first hit taken.
- **Pass Criterion:** Villager notices an approaching zombie and starts fleeing.
- **Fail Criterion:** Zombie walks right up and lands hits while the villager stands motionless.

### Contract 5: Panic Behavior Activation
- **Vanilla Behavior:** Writing `NEAREST_HOSTILE` memory switches the active mode to `Activity.PANIC`. The villager flees at 0.6F speed.
- **Optimized Behavior:** `brain.isActive(Activity.PANIC)` forces 20 Hz tick rate. Navigation and movement controls operate at full speed.
- **Maximum Latency:** 0 ticks after entering panic.
- **Pass Criterion:** Sprinting, panic sounds, seeking shelter, or ringing the bell.
- **Fail Criterion:** Slowed movement during panic or stalling mid-flee.

### Contract 6: Golem Sensing & Spawning
- **Vanilla Behavior:** Villagers panic or share gossip near the bell (`MEET`), accumulating the golem spawn counter within a 16-block radius.
- **Optimized Behavior:** Gossip during `Meet` executes at 4-tick intervals (200 ms); panic-triggered golem spawning runs at 20 Hz.
- **Maximum Latency:** Under 4 ticks.
- **Pass Criterion:** Iron golem spawns properly in villages/iron farms.
- **Fail Criterion:** Golems stop spawning in iron farms.

### Contract 7: Day/Night Schedule Transitions
- **Vanilla Behavior:** `UpdateActivityFromSchedule` checks for schedule transitions with a 20-tick cooldown.
- **Optimized Behavior:** Schedule polling executes at the stationary throttling rate (every 4–10 ticks).
- **Maximum Latency:** At most 10 ticks (0.5 sec) past vanilla day-phase transition time.
- **Pass Criterion:** Villagers switch activities at dawn, work, meet, and sleep phases.
- **Fail Criterion:** Villager stays standing by its bed during the day or at work at night.

### Contract 8: Workstation POI Acquisition
- **Vanilla Behavior:** An unemployed villager scans available `PoiTypes` and claims a free block, acquiring a profession.
- **Optimized Behavior:** For unemployed villagers (`profession == NONE`), throttling is disabled (strictly 20 Hz).
- **Maximum Latency:** 0 ticks.
- **Pass Criterion:** Villager immediately claims a placed lectern/composter.
- **Fail Criterion:** Unemployed villager ignores a newly placed workstation block.

### Contract 9: Bed POI Claiming
- **Vanilla Behavior:** In the evening, the villager searches for a bed in range and stores it in `MemoryModuleType.HOME`.
- **Optimized Behavior:** While pathfinding to a bed, navigation is active (`!getNavigation().isDone()`), running at 20 Hz.
- **Maximum Latency:** 0 ticks while moving.
- **Pass Criterion:** Villager locates a bed and lies down in it.
- **Fail Criterion:** Villager sleeps on the floor or wanders in circles.

### Contract 10: Bed Sleep State & Waking
- **Vanilla Behavior:** Upon reaching the bed, the villager sets `entity.isSleeping() == true` and lies still. Wakes in the morning.
- **Optimized Behavior:** Sleep is throttled to 2 Hz (every 10 ticks) strictly via `entity.isSleeping()`. At dawn, `UpdateActivityFromSchedule` switches activity and the villager stands up.
- **Maximum Latency:** 10 ticks (0.5 sec) to get out of bed at dawn.
- **Pass Criterion:** Villager lies in bed, maintains sleep animation, and wakes cleanly in the morning.
- **Fail Criterion:** Stuck in bed after morning arrives.

### Contract 11: Damage & Knockback
- **Vanilla Behavior:** A hit from a player, cactus, or mob sets `hurtTime = 10` and applies knockback velocity.
- **Optimized Behavior:** `hurtTime > 0 || isOnFire()` immediately forces 20 Hz.
- **Maximum Latency:** 0 ticks (instant).
- **Pass Criterion:** Smooth knockback, red damage flash, hurt sound, and fleeing.
- **Fail Criterion:** Delayed hit reaction or ignored knockback.

### Contract 12: Navigation Continuity
- **Vanilla Behavior:** `PathNavigation.tick()` advances the mob along path nodes every tick.
- **Optimized Behavior:** While `!getNavigation().isDone()`, the villager ticks at 20 Hz.
- **Maximum Latency:** 0 ticks.
- **Pass Criterion:** Smooth walking without stuttering or animation jitter.
- **Fail Criterion:** Choppy steps, getting stuck on stairs or in doorways.

### Contract 13: Workstation POI Release on Block Break
- **Vanilla Behavior:** Player breaks the villager's workstation; the villager detects the missing block via sensor and loses its profession (if never traded).
- **Optimized Behavior:** POI validity checks run within the stationary villager throttling interval.
- **Maximum Latency:** Up to 4 ticks (0.2 sec).
- **Pass Criterion:** Breaking the block causes the villager to lose its profession.
- **Fail Criterion:** Villager remains bound to air where the broken block stood.

### Contract 14: Raid Bells & Celebrations
- **Vanilla Behavior:** During a raid, villagers run to the bell and hide in houses (`Activity.RAID` / `HIDE`). After victory, they launch fireworks (`CelebrateVillagersSurvivedRaid`).
- **Optimized Behavior:** Raid modes (`Activity.RAID`, `PANIC`, `HIDE`) trigger active navigation and run at 20 Hz.
- **Maximum Latency:** 0 ticks during an active raid.
- **Pass Criterion:** Bell ringing, sheltering indoors, and victory celebration.
- **Fail Criterion:** Indifference to raid or strolling under pillager arrows.

### Contract 15: Gossip & Popularity System
- **Vanilla Behavior:** During `Activity.MEET`, villagers exchange gossip regarding trades, golems, and player attacks.
- **Optimized Behavior:** `TradeWithVillager` behavior and gossip sharing execute at 5 Hz (every 200 ms).
- **Maximum Latency:** Up to 4 ticks within the multi-second meet phase.
- **Pass Criterion:** Zombie villager curing discounts and attack penalties propagate correctly.
- **Fail Criterion:** Lost discounts or permanent golem neutrality toward an aggressor.

### Contract 16: Persistence & Clean State on Reload
- **Vanilla Behavior:** Memory and profession state are serialized into chunk NBT.
- **Optimized Behavior:** All throttler fields are transient, computed on the fly from entity properties, and never saved to NBT.
- **Maximum Latency:** 0 ticks.
- **Pass Criterion:** After server restart, villagers restore professions, levels, and trades cleanly.
- **Fail Criterion:** Corrupted NBT or crashes on chunk load.

### Contract 17: Zombie Villager Conversion & Curing
- **Vanilla Behavior:** A fatal zombie hit converts the villager into a `ZombieVillager`, preserving profession. Weakness potion + golden apple cures it back with discounts.
- **Optimized Behavior:** Upon taking fatal damage, the villager is running at 20 Hz. Conversion proceeds natively.
- **Maximum Latency:** 0 ticks.
- **Pass Criterion:** Full zombification and curing cycle works with zero issues.
- **Fail Criterion:** Villager vanishes instead of converting or stalls during curing.
