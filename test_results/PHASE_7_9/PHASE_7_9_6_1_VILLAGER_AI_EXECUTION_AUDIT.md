# Phase 7.9.6.1 — Villager AI Execution Path Audit

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21 (Eclipse Temurin 21.0.6+7-LTS)  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Mode:** READ-ONLY (No mod source code modified)  
**Date:** 2026-11-03  
**Status:** COMPLETED (Deliverable Subphase 7.9.6.1)

---

## 1. Introduction & Audit Objectives

The objective of this stage is to perform a rigorous analysis of the actual decompiled bytecode and source code of Minecraft 1.21.1 and NeoForge 21.1.265 (`sourcesAndCompiledWithNeoForge_4015067ba59bb5b3c275335def8de7003a95acd6_output.jar`) in order to:
1. Build an exact, verified call graph of a villager tick from the server world loop down to internal `Brain` components.
2. Record exact method descriptors and signatures.
3. Clearly separate logic executed **inside** `Brain.tick()` from logic located **outside** in `Villager.customServerAiStep()` and `Mob.serverAiStep()`.
4. Resolve the contradiction between the Phase 7.9.3 and Phase 7.9.5 reports regarding where `Schedule` / `Activity` updates execute.
5. Verify Mixin integration points and define the safe optimization surface.

---

## 2. Verified Call Graph

In Minecraft 1.21.1, the Villager AI execution chain is as follows:

```
ServerLevel.tickNonPassenger(Entity entity)  [20 Hz]
 │
 ├── EntityTickEvent.Pre (NeoForge Event Bus)
 ├── Villager.tick()  [LivingEntity.tick() -> LivingEntity.baseTick() -> Mob.tick()]
 │    ├── tick() counters: unhappyCounter, etc.
 │    └── Mob.aiStep()
 │         ├── super.aiStep() -> LivingEntity.aiStep()
 │         │    ├── isEffectiveAi() check
 │         │    └── LivingEntity.serverAiStep() -> overridden in Mob.serverAiStep() [HEAD KtfProfiler]
 │         │         │
 │         │         ├── this.noActionTime++ (inactivity/despawn counter)
 │         │         ├── this.sensing.tick() (Vanilla sensing cache)
 │         │         ├── targetSelector.tick() / tickRunningGoals() (empty on Villager)
 │         │         ├── goalSelector.tick() / tickRunningGoals() (basic goals on Villager)
 │         │         ├── this.navigation.tick() (GroundPathNavigation)
 │         │         │
 │         │         ├── this.customServerAiStep() -> overridden in Villager.customServerAiStep()
 │         │         │    │
 │         │         │    ├── [INSIDE BRAIN] Profiler.push("villagerBrain")
 │         │         │    ├── this.getBrain().tick((ServerLevel) this.level(), this);
 │         │         │    │    │
 │         │         │    │    ├── 1. forgetOutdatedMemories()  [iterates Map<MemoryModuleType, ExpirableValue>]
 │         │         │    │    ├── 2. tickSensors(level, this)  [9 sensors: decrements timeToTick & calls doTick()]
 │         │         │    │    ├── 3. startEachNonRunningBehavior(level, this)
 │         │         │    │    │       └── Evaluates BehaviorControl (including UpdateActivityFromSchedule!)
 │         │         │    │    └── 4. tickEachRunningBehavior(level, this)
 │         │         │    │            └── Ticking active behaviors (WorkAtPoi, SleepInBed, etc.)
 │         │         │    └── Profiler.pop()
 │         │         │
 │         │         │    ├── [OUTSIDE BRAIN 1] if (this.assignProfessionWhenSpawned) { ... }
 │         │         │    ├── [OUTSIDE BRAIN 2] if (!this.isTrading() && this.updateMerchantTimer > 0) { ... }
 │         │         │    │                          └── Career Level-up Progression (Regeneration 200, +1 Level)
 │         │         │    ├── [OUTSIDE BRAIN 3] if (this.lastTradedPlayer != null) { onReputationEvent(TRADE); }
 │         │         │    ├── [OUTSIDE BRAIN 4] if (!this.isNoAi() && random.nextInt(100) == 0) { getRaidAt(); }
 │         │         │    ├── [OUTSIDE BRAIN 5] if (profession == NONE && isTrading()) { stopTrading(); }
 │         │         │    └── super.customServerAiStep() (no-op in Mob)
 │         │         │
 │         │         ├── moveControl.tick()
 │         │         ├── lookControl.tick()
 │         │         ├── jumpControl.tick()
 │         │         └── sendDebugPackets()
 │         │
 │         └── pushEntities() [HEAD LivingEntityMixin: skip for sleeping mobs]
 │
 └── EntityTickEvent.Post (NeoForge Event Bus)
```

---

## 3. Exact Method Descriptors & Signatures

Based on decompiled bytecode analysis (`javap -s -p`):

| Class | Method | Signature / Bytecode Descriptor | Call Frequency | Purpose |
|---|---|---|---|---|
| `net.minecraft.server.level.ServerLevel` | `tickNonPassenger` | `(Lnet/minecraft/world/entity/Entity;)V` | 20 Hz | Main server entity tick loop |
| `net.minecraft.world.entity.LivingEntity`| `aiStep` | `()V` | 20 Hz | General living entity AI step |
| `net.minecraft.world.entity.LivingEntity`| `serverAiStep` | `()V` | 20 Hz | Base server AI step (empty) |
| `net.minecraft.world.entity.Mob` | `serverAiStep` | `()V` | 20 Hz (`final`) | Coordinates navigation, controls, and `customServerAiStep` call |
| `net.minecraft.world.entity.npc.Villager` | `customServerAiStep` | `()V` | 20 Hz (`protected`) | Root Villager AI entry point and `Brain.tick()` |
| `net.minecraft.world.entity.ai.Brain` | `tick` | `(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V` | 20 Hz (`public`) | Full Villager Brain tick cycle (memories, sensors, behaviors) |
| `net.minecraft.world.entity.ai.Brain` | `tickSensors` | `(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V` | 20 Hz (`private`) | Iterates over 9 registered sensors |
| `net.minecraft.world.entity.ai.Brain` | `startEachNonRunningBehavior` | `(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V` | 20 Hz (`private`) | Combinatorial traversal of priority tiers and starting non-running behaviors |
| `net.minecraft.world.entity.ai.Brain` | `tickEachRunningBehavior` | `(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V` | 20 Hz (`private`) | Ticks active behaviors (`BehaviorControl.tickOrStop`) |
| `net.minecraft.world.entity.ai.Brain` | `updateActivityFromSchedule` | `(JJ)V` | Inside Brain (`public`)| Checks and transitions active `Activity` based on time of day |
| `net.minecraft.world.entity.ai.sensing.Sensor` | `tick` | `(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V` | 20 Hz (`final`)| Decrements `timeToTick` and calls `doTick()` |

---
## 4. Contradiction Resolution: Where Do Schedule Updates Execute?

### 4.1 Core Contradiction in Prior Documents
- The **Phase 7.9.3** report stated: *"Naively canceling `serverAiStep()` via `ci.cancel()` froze the Brain state machine, blocking schedule transitions and restocking."*
- The **Phase 7.9.5** document claimed: *"Intercepting only `Brain.tick()` keeps `super.customServerAiStep()` alive, so schedule updates continue running every tick."*

### 4.2 Empirical Source Verification on 1.21.1
The audit located the exact call sites of `updateActivityFromSchedule(long dayTime, long gameTime)`:
1. `updateActivityFromSchedule` is called in **ONLY 2 PLACES**:
   - Upon villager initialization in `Villager.registerBrainGoals()` (one-time setup).
   - Inside `Brain.tick()` as a behavior: `UpdateActivityFromSchedule.create()`.
2. `net.minecraft.world.entity.ai.behavior.UpdateActivityFromSchedule` implements `BehaviorControl<LivingEntity>` and is registered at priority `99` across all core behavior packages (`VillagerGoalPackages`):
   - `getWorkPackage()` (`Activity.WORK`)
   - `getPlayPackage()` (`Activity.PLAY`)
   - `getRestPackage()` (`Activity.REST`)
   - `getMeetPackage()` (`Activity.MEET`)
   - `getIdlePackage()` (`Activity.IDLE`)
3. **OUTSIDE `Brain.tick()`, NO SCHEDULE UPDATE CALL EXISTS AT ALL!** Neither `Villager.customServerAiStep()`, nor `Mob.serverAiStep()`, nor `super.customServerAiStep()` has anything to do with schedule updates.
4. **Conclusion:**
   - The claim in Phase 7.9.5 that schedules would continue updating outside Brain via `super.customServerAiStep()` **was factually incorrect**.
   - However, `Brain.updateActivityFromSchedule` includes a built-in vanilla guard:
     ```java
     if (p_21864_ - this.lastScheduleUpdate > 20L) {
         this.lastScheduleUpdate = p_21864_;
         Activity activity = this.getSchedule().getActivityAt((int)(p_21863_ % 24000L));
         if (!this.activeActivities.contains(activity)) {
             this.setActiveActivityIfPossible(activity);
         }
     }
     ```
     Vanilla Minecraft **itself checks schedule changes at most once every 20 ticks (once per second)**!
   - If `Brain.tick()` is throttled, for instance to 5 Hz (every 4 ticks) or 2 Hz (every 10 ticks), `UpdateActivityFromSchedule` fires once every 4 or 10 ticks. The day-phase transition delay is at most 0.2–0.5 seconds, which is completely imperceptible to players.
   - **However, if `Brain.tick()` is canceled entirely (0 Hz), the schedule will never update!**

---

## 5. Audit of Villager Logic Outside Brain (`Villager.customServerAiStep`)

Inside `Villager.customServerAiStep()`, outside the `this.getBrain().tick()` call, the following critical blocks reside:

```java
// 1. Reset spawn profession assignment flag
if (this.assignProfessionWhenSpawned) {
    this.assignProfessionWhenSpawned = false;
}

// 2. Career Level-Up Celebration timer
if (!this.isTrading() && this.updateMerchantTimer > 0) {
    this.updateMerchantTimer--;
    if (this.updateMerchantTimer <= 0) {
        if (this.increaseProfessionLevelOnUpdate) {
            this.increaseMerchantCareer();
            this.increaseProfessionLevelOnUpdate = false;
        }
        this.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0));
    }
}

// 3. Dispatch trade reputation event
if (this.lastTradedPlayer != null && this.level() instanceof ServerLevel) {
    ((ServerLevel)this.level()).onReputationEvent(ReputationEventType.TRADE, this.lastTradedPlayer, this);
    this.level().broadcastEntityEvent(this, (byte)14);
    this.lastTradedPlayer = null;
}

// 4. Periodic raid check
if (!this.isNoAi() && this.random.nextInt(100) == 0) {
    Raid raid = ((ServerLevel)this.level()).getRaidAt(this.blockPosition());
    if (raid != null && raid.isActive() && !raid.isOver()) {
        this.level().broadcastEntityEvent(this, (byte)42);
    }
}

// 5. Guard against trading without a profession
if (this.getVillagerData().getProfession() == VillagerProfession.NONE && this.isTrading()) {
    this.stopTrading();
}
```

### Important Correction: `updateMerchantTimer` Does NOT Handle Trade Restocking!
- `updateMerchantTimer` is **solely responsible for merchant career level-ups** (Novice -> Apprentice -> Journeyman -> Expert -> Master) and granting Regeneration with happy particles after completing a trade.
- Actual **Trade Restocking** occurs inside the `WorkAtPoi.useWorkstation()` behavior, which executes **inside `Brain.tick()`** during the `Activity.WORK` phase:
  ```java
  // WorkAtPoi.java
  if (p_24817_.shouldRestock()) {
      p_24817_.restock();
  }
  ```
- Moreover, `WorkAtPoi` has an internal cooldown `CHECK_COOLDOWN = 300L` (15 seconds). This means in vanilla, a villager checks for restocking at its workstation not every tick, but once every 15 seconds while within 1.73 blocks of its profession block.

---

## 6. Villager Sensors & Hidden Timers (`timeToTick`)

A villager initializes exactly 9 sensor types (`Villager.SENSOR_TYPES`):

1. `SensorType.NEAREST_LIVING_ENTITIES` (baseline scan of nearby living entities).
2. `SensorType.NEAREST_PLAYERS` (finds nearest players).
3. `SensorType.NEAREST_ITEMS` (finds dropped items for farmers/bread pickup).
4. `SensorType.NEAREST_BED` (searches for a bed in radius, `scanRate = 20`).
5. `SensorType.HURT_BY` (reacts to attackers).
6. `SensorType.VILLAGER_HOSTILES` (scans for zombies, pillagers, illusioners, vexes, `scanRate = 20`).
7. `SensorType.VILLAGER_BABIES` (finds baby villagers).
8. `SensorType.SECONDARY_POIS` (scans for secondary profession blocks, `scanRate = 40`).
9. `SensorType.GOLEM_DETECTED` (checks for iron golem presence, `scanRate = 80`).

### Sensor Decrement Mechanics:
Every sensor inherits:
```java
public final void tick(ServerLevel level, E entity) {
    if (--this.timeToTick <= 0L) {
        this.timeToTick = (long)this.scanRate;
        this.doTick(level, entity);
    }
}
```
**Critical Consequence:**
If `Brain.tick()` is throttled, `--this.timeToTick` decrements less frequently.
If `Brain.tick()` is called 1 in 4 ticks (5 Hz), a sensor with `scanRate = 20` fires not after 20 ticks (1 sec), but after $20 \times 4 = 80$ ticks (4 seconds)!
**For the hostile sensor (`VillagerHostilesSensor`), a 4-second delay is unacceptable** — a zombie could kill the villager before it ever enters `Activity.PANIC`.
This proves any throttling system must explicitly account for threat detection rather than relying on `PANIC` self-activating while sensors are throttled.

---

## 7. Bed Sleeping: `LivingEntity.isSleeping()` vs `Activity.REST`

The Phase 7.9.5 report proposed using `brain.isActive(Activity.REST)` as the criterion for sleeping in a bed.
Auditing `SleepInBed.java` and `LivingEntity.java` proved this assumption wrong:
1. `Activity.REST` activates on schedule in the evening (e.g., at 12000 ticks).
2. During `Activity.REST`, the villager:
   - Searches for a path to a bed (`SetClosestHomeAsWalkTarget`).
   - Walks through doors and the village (`InsideBrownianWalk`).
   - Only after getting within 1.14 blocks of the bed calls `entity.startSleeping(bedPos)`.
3. If the villager were throttled to 2 Hz immediately upon entering `Activity.REST`, a villager walking to bed would slow its pathfinding 10x and get stuck outside at night.
4. **Safe Invariant:**
   Check `entity.isSleeping()` instead of `Activity.REST`, which in `LivingEntity` is implemented as `return this.getSleepingPos().isPresent();` — an instant $O(1)$ synced-data check with zero allocations.

---
## 8. Conclusions & Requirements for Stage 2 (Instrumentation)

1. **Profiler Measurement Points:**
   Instrument:
   - `Villager.customServerAiStep` (total villager AI duration).
   - `Brain.tick` (total Brain duration).
   - `Brain.tickSensors` and individual sensors (sensor load share).
   - `Brain.startEachNonRunningBehavior` and `tickEachRunningBehavior` (behavior traversal share).
2. **Phase 7.9.3 / 7.9.5 Contradictions Resolved:**
   Proven that `UpdateActivityFromSchedule` lives inside `Brain.tick()`. Brain throttling is valid only with bounded tick quanta (no more than 4–10 ticks) or forced schedule evaluation on time boundaries.
3. **Safe Optimization Surface:**
   Clear 20 Hz fast-exit flags identified:
   - `isTrading()`
   - `hurtTime > 0`
   - `isSleeping()` (instead of `Activity.REST`)
   - `!getNavigation().isDone()` (active movement)
   - Hostile detection (via direct polling or guaranteed sensor ticks).

*Stage 1 audit completed without modifying project source code.*
