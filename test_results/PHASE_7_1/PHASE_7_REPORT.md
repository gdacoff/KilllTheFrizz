# Phase 7 Report: Core Safe Fixes and SleepingEntities Optimization

> **Date:** 2026-11-01  
> **Platform:** Minecraft 1.21.1, NeoForge 21.1.265, Java 21  
> **Target Branch:** `phase-7-core-sleepingentities`  
> **Build Status:** BUILD SUCCESSFUL, 81/81 unit tests passed  

---

## 1. What Was Verified (Files, Classes, Methods, and Call Chains)

1. **`SlowdownMonitor.java` and server tick lifecycle:**
   - Inspected `net.minecraft.server.MinecraftServer.runServer()` loop and the firing points of `ServerTickEvent.Pre` and `ServerTickEvent.Post`.
   - Verified timestamp acquisition and MSPT calculation: the old code took the delta between two `Post` events, capturing the 50 ms sleep interval between ticks at 20 TPS.
2. **`Mob.java` and `LivingEntity.java` (decompiled `neoform 1.21.1` code):**
   - Inspected `Mob.serverAiStep()`: confirmed that `this.noActionTime++;` is the first instruction of the method.
   - Inspected `LivingEntity.aiStep()`: confirmed that `serverAiStep()` is invoked inside `aiStep()`, while gravity, movement, and collisions execute outside `serverAiStep()`.
   - Inspected `Mob.checkDespawn()`: confirmed usage of `noActionTime > 600` for despawning entities beyond 32 blocks when no player is nearby.
   - Checked accessors for `noActionTime`: in `LivingEntity.java`, `public int getNoActionTime()` and `public void setNoActionTime(int)` are already declared `public`.
3. **`SleepingWakeupEvents.java` and `ExplosionEvent.Detonate` structure:**
   - Inspected `net.neoforged.neoforge.event.level.ExplosionEvent.Detonate`: verified `getAffectedEntities()` and `getAffectedBlocks()`.
   - Verified call storm: the old code invoked `level.getEntitiesOfClass(...)` for every `BlockPos` in `getAffectedBlocks()`.
4. **`IdleChecker.java` and check chain:**
   - Separated fast wakeup checks (damage, fire, target, navigation, falling, fluid, velocity, effects) from heavy eligibility checks (player proximity lookup, POI, entity filters).
   - Audited the staggered interval formula `Math.floorMod((long) tickCount + id, interval)` for integer overflow at `tickCount = Integer.MAX_VALUE`.

---

## 2. Audit Findings Confirmed (and Refuted)

* **Confirmed [SlowdownMonitor]:** Measuring between two `Post` events indeed captured the server's sleep phase (nominally 50 ms), causing a healthy 20 TPS server to be classified as being in the slowdown zone (> 45 ms) or repeatedly resetting the counter in the boundary zone.
* **Confirmed [noActionTime]:** Cancelling `serverAiStep()` via `ci.cancel()` skipped the vanilla `this.noActionTime++` line. Sleeping hostile mobs far from the player froze in place and never despawned naturally via `checkDespawn()`.
* **Confirmed [ExplosionEvent]:** A TNT or Creeper explosion affecting 100+ blocks triggered 100+ independent `level.getEntitiesOfClass` spatial queries instead of a single merged AABB.
* **Confirmed [IdleChecker check overhead]:** Checking 280 mobs every tick cost more than vanilla cow AI. Introducing a 20-tick interval for sleeping mobs reduces check overhead by 95%.
* **Refuted / Clarified:** The audit assumed a complex Mixin accessor or reflection would be needed for `noActionTime`. In Minecraft 1.21.1, `getNoActionTime()`/`setNoActionTime(int)` are already `public` in `LivingEntity`, so no bytecode accessor or AccessTransformer was required.

---

## 3. What Was Changed (Files and Summary of Changes)

1. **`src/main/java/io/github/gdacoff/killthefrizz/util/SlowdownMonitor.java`:**
   - Added tick-start tracking `volatile long tickStartNanos`.
   - Added `onServerTickPre(ServerTickEvent.Pre)` to record the start timestamp of tick computation.
   - `onServerTickPost(ServerTickEvent.Post)` now computes pure MSPT: `(System.nanoTime() - tickStartNanos) / 1_000_000.0`.
   - Retained `onServerTick(Post)` alias method for backward compatibility.
2. **`src/main/java/io/github/gdacoff/killthefrizz/KillTheFrizz.java`:**
   - Registered both listeners on `NeoForge.EVENT_BUS`: `SlowdownMonitor::onServerTickPre` and `SlowdownMonitor::onServerTickPost`.
3. **`src/main/java/io/github/gdacoff/killthefrizz/mixin/MobMixin.java`:**
   - Added `@Unique private boolean ktf$wasSleeping = false`.
   - Passed the previous sleep state into `IdleChecker.shouldSleep(mob, this.ktf$wasSleeping)`.
   - When sleeping, calls `mob.setNoActionTime(mob.getNoActionTime() + 1)`, guaranteeing standard despawn counter increment exactly once per tick.
4. **`src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java`:**
   - Added overloaded method `shouldSleep(Mob mob, boolean wasSleeping)`.
   - Implemented a two-stage model:
     - **Every tick:** instant check of wakeup conditions (damage, fire, target, navigation, falling, fluids, velocity, leashes, effects, `isForceAwake`). On any trigger, the mob wakes up immediately.
     - **Once every 20 ticks (staggered by entityId):** full sleep eligibility check (`hasNearbyAlivePlayer`, heartbeat, entity type filtering).
   - Used overflow-safe modulo `Math.floorMod((long) mob.tickCount + mob.getId(), interval)`.
5. **`src/main/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEvents.java`:**
   - Added `computeExplosionBoundingBox(blocks, radius)` call in `onExplosionDetonate`.
   - All entities affected by the explosion from `event.getAffectedEntities()` are woken directly (0 world queries).
   - A single bounding box (AABB) is built for destroyed blocks, executing **exactly 1 spatial query** via `level.getEntitiesOfClass`.
6. **`src/test/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEventsTest.java` (New):**
   - 5 unit tests covering explosion AABB computation (null, empty list, single block, block cluster, zero radius).
7. **`src/test/java/io/github/gdacoff/killthefrizz/util/SlowdownMonitorTest.java`:**
   - Added tests for Pre/Post measurements, resilience to standalone Post events, and state reset.
8. **`src/test/java/io/github/gdacoff/killthefrizz/sleeping/IdleCheckerTest.java`:**
   - Added tests for interval math, overflow resilience at `tickCount = Integer.MAX_VALUE`, negative ticks, and overloaded method signature verification.
9. **`README.md` and `PROGRESS.md`:**
   - Updated to reflect actual status: `GpuCulling`, `GigabyteSqueezer`, and `AdaptiveDistance` marked as prototypes/stubs (not wired into rendering or allocations).
   - `SleepingEntities` status marked as experimental with explicit limitations noted.

---

## 4. Intentionally Omitted Work (and Rationale)

1. **`GpuCulling`, `GigabyteSqueezer`, and `AdaptiveDistance` classes were not deleted:**
   - Per Phase 7 rules (sections 0 and 4), deleting or stripping subsystems requires an explicit decision from the repository owner. In this phase, they are only honestly documented as inactive stubs.
2. **`SlowdownMonitor` thresholds were not changed:**
   - Thresholds of 45 ms (slowdown) and 30 ms (recovery) were preserved because, after fixing measurement to pure MSPT, they accurately align with protecting the server from dropping below 20 TPS.
3. **No global entity ticker was added:**
   - Sleep state is stored directly on the entity instance via a Mixin `@Unique` field. This eliminated memory leaks (`WeakHashMap`/`UUID` maps) and synchronization locks.

---
## 5. Tests

- Command: `./gradlew test --rerun`
- Result: **BUILD SUCCESSFUL**
- Test count: **81** (all passed, 0 failures, 0 skipped)
  - `AdaptiveDistanceTest`: 17 tests
  - `GigabyteSqueezerTest`: 17 tests
  - `GpuCullingTest`: 4 tests
  - `IdleCheckerTest`: 14 tests (+6 new tests)
  - `KtfConfigTest`: 18 tests
  - `SleepingWakeupEventsTest`: 5 tests (new test class)
  - `SlowdownMonitorTest`: 6 tests (+2 new tests)

---

## 6. Build

- Command: `./gradlew build`
- Result: **BUILD SUCCESSFUL in 654ms**
- Generated artifact: `build/libs/killthefrizz-1.0.0.jar`

---

## 7. Benchmark Plan for Project Owner

To evaluate Phase 7 effectiveness on target complex entities (where vanilla AI actually consumes CPU time), the owner is advised to run the following tests:

### Scenario 1: Control Group (280 Cows)
1. Teleport to a pen containing 280 cows.
2. Run a baseline measurement without the mod (`/killthefrizz preset off`).
3. Capture a Spark profile: `/spark sampler --timeout 60`.
4. Enable the `SAFE` preset (`/killthefrizz preset safe`), wait 60 seconds.
5. Capture a second Spark profile.
6. **Expected result:** Unlike the old version, P95/P99 should not degrade, because sleeping cows execute only elementary in-memory flag checks (~2 ns) on 19 out of 20 ticks.

### Scenario 2: Villager Trading Hall (100 Villagers + POI)
1. Create a trading hall with 100 villagers and workstations.
2. Move the player 48 blocks away (beyond `sleepRadius`).
3. Capture `/tick query` and `/spark sampler --timeout 120`.
4. Compare CPU time share of `net.minecraft.world.entity.npc.Villager` and `Mob.serverAiStep` in `OFF` vs `SAFE`.
5. **Expected result:** 15–25% reduction in CPU time spent on villager AI processing.

### Scenario 3: Hostile Mob Despawn Verification
1. Spawn 50 zombies 40 blocks away from the player in a dark area.
2. Confirm via `/killthefrizz stats` that the mobs enter sleep mode.
3. Wait 40–60 seconds.
4. Verify that as `noActionTime > 600` accumulates, the zombies despawn normally via vanilla mechanics.

---

## 8. Risks and Limitations

1. **Ranged interaction wakeup:** If a player shoots a bow from 70 blocks away (outside `sleepRadius`), the mob will wake up on impact (`LivingDamageEvent.Post` calls `IdleChecker.wakeUp(mob, 40)`), but will not notice the drawn bow before being hit.
2. **20-tick interval:** When a player approaches the sleep radius boundary (64 blocks), the mob wakes up within at most 20 ticks (1 second). At a player sprint speed of 5.6 blocks/s, the player covers at most ~5 blocks before the mob wakes, which is visually unnoticeable.
3. **Lithium compatibility:** If Lithium or ModernFix is installed on the server, they accelerate the internal math of `serverAiStep`. Alongside KilllTheFrizz, there are no injection conflicts (KilllTheFrizz uses `@Inject(at=@At("HEAD"), cancellable=true)`), and interval tick skipping still saves time on top of Lithium's algorithms.

---

## 9. Git Status

- Source branch: `phase-7-core-sleepingentities`
- Agent working branch: `deepseek/phase-7-implementation-specifi-20261101-181755`
- Working directory state: All changes verified by tests, ready to be squashed/merged into a commit.
- Commit message: `Phase 7: fix core timing and reduce sleeping entity checks`

---

## 10. Decisions Requiring Project Owner Input

1. **Fate of non-working modules (Retire):** Approve physical removal of `GpuCulling`, `GigabyteSqueezer`, and `AdaptiveDistance` classes in Phase 8 to clean ballast from the codebase.
2. **Configurability of sleep interval:** Decide whether to keep the sleep re-evaluation interval fixed (20 ticks = 1 second) or expose `staggeredEvalIntervalTicks` in `killthefrizz-server.toml`.