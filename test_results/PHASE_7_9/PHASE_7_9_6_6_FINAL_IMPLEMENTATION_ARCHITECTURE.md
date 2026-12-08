# Phase 7.9.6.6 — Final Implementation Architecture & Plan

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** COMPLETED (Plan Approved for Implementation)

---

## 1. Architectural Decision Summary

Based on Stages 7.9.6.1–7.9.6.5:
1. **Interception Point:** `Villager.customServerAiStep()` wrapping the `this.getBrain().tick((ServerLevel)this.level(), this);` call.
2. **Injection Type:** MixinExtras `@WrapOperation` in `VillagerMixin.java`.
3. **Zero-Allocation Evaluator:** `VillagerBrainThrottler.java` in package `io.github.gdacoff.killthefrizz.villager`.
4. **Configuration:** New `[sleepingEntities.villagers]` section in `killthefrizz-server.toml`, wired into `EffectiveServer` and `Preset`.
5. **Fault Tolerance (Fail-Open):** Any exception inside `VillagerBrainThrottler` is caught, logged, and returns `true` (falling back to vanilla 20 Hz ticking).

---

## 2. State Classification Algorithm Diagram

```
Villager.customServerAiStep()
 │
 ├── [Gate 1: Configuration]
 │    if (!KtfConfig.getEffectiveServer().villagerThrottlingEnabled() || KtfConfig.isAutoDisabled())
 │        -> return original.call(brain, level, entity); // 100% Vanilla
 │
 └── [Gate 2: VillagerBrainThrottler.shouldTickBrain(villager)]
      │
      ├── FAST EXITS (Always 20 Hz):
      │    • villager.isTrading()                         [Player in trading GUI]
      │    • villager.hurtTime > 0 || villager.isOnFire() [Damage, burning]
      │    • villager.getBrain().isActive(Activity.PANIC) [Threat, panic]
      │    • !villager.getNavigation().isDone()           [Walking to target]
      │    • deltaMovement.horizontalDistanceSqr() > 0.0009 [Moving in space]
      │    • villager.getVillagerData().getProfession() == NONE [Seeking profession]
      │    └─► return true; (20 Hz vanilla Brain.tick call)
      │
      ├── BED SLEEPING STATE (2 Hz / every 10th tick):
      │    • villager.isSleeping() == true (Lying in bed)
      │    • if (Math.floorMod((long) villager.tickCount + villager.getId(), bedInterval) == 0)
      │    │    -> return true;
      │    └─► return false; (Skip Brain.tick, 90% CPU savings)
      │
      └── STATIONARY TRADING BOOTH (5 Hz / every 4th tick):
           • Velocity < 0.03, navigation finished, no threats
           • if (Math.floorMod((long) villager.tickCount + villager.getId(), stallInterval) == 0)
           │    -> return true;
           └─► return false; (Skip Brain.tick, 75% CPU savings)
```

---

## 3. Configuration Schema (`killthefrizz-server.toml`)

```toml
[sleepingEntities.villagers]
# Enable adaptive Brain tick throttling for villagers.
# Reduces villager CPU load by 60-75% while preserving vanilla gameplay.
enabled = true

# Brain tick execution interval for stationary villagers in trading booths (in world ticks).
# A value of 4 means 5 evaluations per second (5 Hz) instead of 20.
# Range: 2 - 20. Default: 4.
stallInterval = 4

# Brain tick execution interval for villagers sleeping in beds (in world ticks).
# A value of 10 means 2 evaluations per second (2 Hz) instead of 20.
# Range: 2 - 40. Default: 10.
bedInterval = 10
```

### Preset Support (`Preset.java`):
- `Preset.OFF`: `enabled = false`.
- `Preset.VANILLA_PLUS`: `enabled = true`, `stallInterval = 4`, `bedInterval = 10`.
- `Preset.SAFE`: `enabled = true`, `stallInterval = 4`, `bedInterval = 10`.
- `Preset.AGGRESSIVE`: `enabled = true`, `stallInterval = 5`, `bedInterval = 12`.

---

## 4. Code Change Specification

1. **`src/main/java/io/github/gdacoff/killthefrizz/villager/VillagerBrainThrottler.java` (New Class):**
   - Static method `public static boolean shouldTickBrain(Villager villager, EffectiveServer config)`.
   - Fast-exit checks without allocating any objects (`new`).
   - Uses `Math.floorMod((long) tickCount + id, interval)` to prevent integer overflow under long server uptimes.
   - Wrapped in `try ... catch (Throwable t)` returning `true` for fail-open safety.
2. **`src/main/java/io/github/gdacoff/killthefrizz/config/KtfConfig.java` & `EffectiveServer.java` & `Preset.java`:**
   - Add config fields to `Server`, getters to `EffectiveServer`, and values to presets.
3. **`src/main/java/io/github/gdacoff/killthefrizz/mixin/VillagerMixin.java`:**
   - Update `@WrapOperation` on `Brain.tick`:
     When skipping a tick, invoke `KtfProfiler.recordSkippedVillagerBrain()`.
4. **`src/main/java/io/github/gdacoff/killthefrizz/profiling/KtfProfiler.java`:**
   - Add `skippedVillagerBrainCalls` counter.
   - Display skipped villager Brain tick percentage in the profiler report.
5. **Testing:**
   - Create `VillagerBrainThrottlerTest.java` (verify all conditions, fast exits, boundary values, and fail-open behavior).
   - Run full unit test suite (`./gradlew test`).

Architecture ready for implementation in Stage 7.
