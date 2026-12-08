# Phase 7.4 — SleepingEntities Architecture Redesign

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 / NeoForge 21.1.265 / Java 21  
**Status:** Exploratory Architectural Design (READ-ONLY)  
**Base Commit:** `eb2408b`  
**Date:** 2026-11-02  

---

## 1. Introduction and Phase 7.3 Root-Cause Analysis

During the Phase 7.3 audit, it was strictly demonstrated why intercepting `Mob.serverAiStep()` alone did not yield a measurable MSPT reduction on mob farms (250 cows):

```mermaid
pie title CPU tick time distribution for 250 cows in a pen
    "pushEntities (N^2 cow pushing)": 55
    "travel & move (VoxelShape block collisions)": 30
    "aiStep looting (Item pickup search)": 8
    "baseTick & DataSync": 3
    "Mob.serverAiStep (GoalSelector & AI - intercepted)": 4
```

1. **Bottleneck localization:** `Mob.serverAiStep()` accounts for only **3–4% of a passive mob's CPU time**. The remaining **96% of time** is spent in `LivingEntity.aiStep()` on movement physics (`travel()`) and entity pushing (`pushEntities()`).
2. **Mutual pushing effect:** An uncancelled `pushEntities()` continuously imparts velocity impulses to cows, causing the `VELOCITY` (`> 0.0004`) and `NOT_ON_GROUND` checks in `IdleChecker` to constantly wake mobs, turning the optimization into cyclic thrashing.
3. **Villager Brain vs Animal Goals:** While cows have a simple, cheap `goalSelector`, for villagers (`Villager`) the AI component (`Brain.tick()`, `PoiManager`, bed and workstation lookups) is a major source of load.

**Phase 7.4 Solution:** Split the monolithic `SleepingEntities` into a modular five-component architecture explicitly separating intelligence sleep (**AI Sleep**) from physical collision sleep (**Physics Sleep**).

---

## 2. Five-Subsystem Architecture

```mermaid
flowchart TD
    subgraph Core["Core Controllers"]
        ASC["Adaptive Sleep Controller\n(MSPT-driven Throttler)"]
        EST["Entity State Tracker\n(Bitfield Attachment)"]
        WEM["Wakeup Event Manager\n(Zero-latency Bus)"]
    end

    subgraph Managers["Domain Sleep Managers"]
        ASM["AI Sleep Manager\n- Classic Goals\n- Brain / Sensors\n- POI Acquisition"]
        PSM["Physics Sleep Manager\n- Motionless Move Cache\n- Push Decoupling\n- Collision Throttling"]
    end

    ASC --> ASM
    ASC --> PSM
    EST <--> ASM
    EST <--> PSM
    WEM -->|Instant Wake| EST
    WEM -->|Reset Timers| ASM
    WEM -->|Restore Velocity| PSM
```

---

## 3. Subsystem 1: AI Sleep Manager

Responsible for independently sleeping classic Goal-based AI and modern Brain-based AI.

### A. Classic Goal-based AI (`Mob.serverAiStep`)
- **Affected methods:** `Mob.serverAiStep()` (`Mob.java:764`).
- **Safely skippable operations:**
  - `sensing.tick()`
  - `targetSelector.tick()`
  - `goalSelector.tick()`
  - `navigation.tick()` (when path is complete)
  - `moveControl.tick()`, `lookControl.tick()`, `jumpControl.tick()`.
- **Exclusion conditions:** mob has a target (`target != null`), is burning/taking damage (`hurtTime > 0`), is in water/lava, or is being tempted by a player (wheat/seeds).

### B. Brain-based AI (`Villager`, `Piglin`, `Warden`)
- **Affected methods:**
  - `Villager.customServerAiStep()` (`Villager.java:272`).
  - `Brain.tick(ServerLevel, LivingEntity)` (`Brain.java:402`).
  - `Brain.tickSensors(ServerLevel, E)` (`Brain.java:409`).
  - `AcquirePoi.create()` (`AcquirePoi.java:34`).
- **Safely skippable operations for villagers:**
  1. **Sleeping in bed (`Activity.REST`):**
     - When a villager is sleeping in a bed (`entity.isSleeping()`), its bed-search (`NearestBedSensor`) and secondary-block (`SecondaryPoiSensor`) sensors are **completely redundant**.
     - Safe skip: `Brain.tickSensors()` frequency is reduced to once every 100 ticks instead of every tick.
  2. **Working at workstation (`Activity.WORK`):**
     - If a villager has an assigned `JOB_SITE` and is standing near it, searching for a new workstation via `PoiManager.findAllWithType()` within 48 blocks (which triggers A* pathfinding) is frozen for the duration of the work phase.
  3. **No nearby players or threats:**
     - When no players are within 32 blocks and no hostiles are present (`VillagerHostilesSensor` is empty), `Brain.tick()` frequency is reduced from 20 Hz to 2–4 Hz (every 5–10 ticks) staggered by entity ID.

---

## 4. Subsystem 2: Physics Sleep Manager

Eliminates the primary cause of lag in dense mob clusters — mutual pushing and idle block collision checks.

> [!IMPORTANT]
> **Physics Preservation Principle:** Physics is NOT disabled entirely. Gravity, knockback reactions, falling, and player interactions remain 100% intact.

### A. Entity Pushing Optimization (`pushEntities`)
- **Affected method:** `LivingEntity.pushEntities()` (`LivingEntity.java:2876`).
- **Problem mechanics:** 250 cows in a pen perform $250 \times 250 = 62,500$ AABB intersection checks every tick.
- **Safe solution (Mutual Push Damping):**
  - If both colliding entities are resting (`EST.isPhysicsResting() == true`), they are already in stable contact.
  - Repeated mutual injection of micro velocity vectors (`entity.push(this)`) is suppressed.
  - **Exception:** A `Player` or an awake mob retains 100% pushing force and immediately pushes sleeping cows aside.

### B. Skipping Idle `move()` for Stationary Mobs
- **Affected method:** `LivingEntity.handleRelativeFrictionAndCalculateMovement()` (`LivingEntity.java:2368`).
- **Problem mechanics:** `move(MoverType.SELF, deltaMovement)` is called every tick, scanning chunk blocks via `level.getBlockCollisions()`, even when the mob is standing on flat ground and `deltaMovement == Vec3.ZERO`.
- **Safe solution (Stationary Rest):**
  - If `mob.onGround() == true`, horizontal velocity `|deltaMovement| < 1e-6`, acceleration `travelVector == Vec3.ZERO`, and a solid full block is underneath:
  - The `move(SELF)` call is skipped, preserving the current valid position `(x, y, z)`.
  - Vertical gravity is not recomputed until the supporting block changes.

---

## 5. Subsystem 3: Wakeup Event Manager

Centralized zero-latency wakeup dispatching (< 1 tick):

| NeoForge Event | Source | WEM Action |
|---|---|---|
| `LivingDamageEvent.Post` | Any damage | Instant reset of AI Sleep and Physics Sleep for 100 ticks (`wakeUp(100)`). |
| `ExplosionEvent.Detonate` | Explosions | Wake affected entities and AABB `[0, 32]` for 60 ticks. |
| `BlockEvent.NeighborNotifyEvent` | Block changes under mob | If a supporting block under a mob is broken/changed — instant physics wakeup (`Physics Sleep = false`). |
| `EntityMountEvent` | Saddle / boat | Full exclusion from sleep. |
| `PlayerMoveEvent` / Proximity | Player entering 16-block radius | Immediate transition of mob to awake state. |
| Temptation | Player holding wheat | Wakes navigation and AI on the same tick. |

---

## 6. Subsystem 4: Entity State Tracker

Replaces slow in-memory `ConcurrentHashMap<UUID, Long>` collections with direct per-entity caching via NeoForge Data Attachment API or `@Unique` fields on `Entity`:

```java
public final class EntityStateTracker {
    public static final byte FLAG_AI_SLEEPING       = 1 << 0;
    public static final byte FLAG_PHYSICS_RESTING   = 1 << 1;
    public static final byte FLAG_BRAIN_THROTTLED   = 1 << 2;
    public static final byte FLAG_FORCE_AWAKE       = 1 << 3;

    // Stored as 1 byte per entity — zero GC overhead
    private byte flags;
    private int wakeUntilTick;
}
```

- **Advantage:** Checking `(flags & FLAG_AI_SLEEPING) != 0` executes in **1 CPU cycle** without hash map lookups or `Long` / `UUID` autoboxing.

---
## 7. Subsystem 5: Adaptive Sleep Controller

Feedback-driven automatic load regulator (PID-like MSPT control):

```text
MSPT < 25 ms  -> Tier 1: Light sleep (distant passive mobs only, physics 100% active)
MSPT 25-40 ms -> Tier 2: Standard sleep (SAFE: Goal AI + mutual pushEntities damping in pens)
MSPT 40-48 ms -> Tier 3: Deep sleep (Villager Brain POI throttling + Stationary Move Cache)
MSPT > 48 ms  -> Emergency mode (Tickrate shield: skip AI ticks for 90% of out-of-sight mobs)
```

When load drops, the controller smoothly restores full tick frequency, avoiding visual jitter.