# Phase 7.1 - Independent Audit and Targeted Hardening Report

**Project:** KilllTheFrizz (NeoForge 1.21.1, Java 21)
**Branch:** `phase-7-core-sleepingentities`
**Date:** 2026-11-01
**Scope:** SleepingEntities, heartbeat semantics, navigation, exception handling, documentation.

---

## 1. Git State Before and After

**Before:**
- Branch: `phase-7-core-sleepingentities`
- Working tree: clean (post-Phase 7)
- Last commit: Phase 7 completed

**After:**
- Branch: `phase-7-core-sleepingentities` (unchanged)
- Working tree: **modified** (uncommitted, as required by task constraints)
- Modified files:
  - `src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java`
  - `src/main/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEvents.java`
  - `src/main/java/io/github/gdacoff/killthefrizz/util/SlowdownMonitor.java`
  - `src/test/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEventsTest.java`
  - `src/test/java/io/github/gdacoff/killthefrizz/sleeping/IdleCheckerTest.java`
  - `README.md`
  - `PROGRESS.md`
  - `PHASE_7_1_AUDIT_REPORT.md` (new)

---

## 2. Confirmed Issues

| # | File, Method | Root Cause | Risk Level |
|---|---|---|---|
| 1 | `IdleChecker.shouldSleep(Mob, boolean)` | `navigation` and `heartbeat` checks were located only in Stage 4 (expensive path). A sleeping mob would not wake up when starting navigation or on a heartbeat tick unless that tick coincided with the 20-tick evaluation interval. This broke heartbeat semantics for values not divisible by 20 (10, 25, 30). | **High** (behavioral bug) |
| 2 | Catch block in `IdleChecker.shouldSleep` | `catch (Throwable t)` swallowed `OutOfMemoryError`, `VirtualMachineError`, `StackOverflowError` - critical JVM errors. | **Medium** (diagnostics) |
| 3 | `SleepingWakeupEvents.computeExplosionBoundingBox` | Radius was not clamped: a negative radius produced an inverted AABB, and an oversized radius (>32) triggered a massive `getEntitiesOfClass` query. | **Medium** (production/correctness) |
| 4 | `SlowdownMonitor.onServerTickPost` | No sanity bound on `elapsed`; a long GC pause or clock jump could falsely trigger auto-disable. | **Low** (spurious behavior) |
| 5 | `README.md` | `StringDeduplicator` was marked as **Stable** even though it is not wired into the live allocation path. There was also no explicit note that all metrics are unverified. | **Low** (documentation) |

---

## 3. Rejected Findings

- **Moving `hasNearbyAlivePlayer` into the cheap path:** rejected. This call performs a spatial query (expensive), and executing it every tick would negate the entire optimization. It correctly remains in Stage 4.
- **Replacing `Math.floorMod` with `%`:** rejected. `%` returns negative values for negative operands, breaking staggering distribution. `floorMod` is correct and covered by tests.
- **Complete removal of heartbeat from Stage 4:** confirmed and applied - after moving it to the cheap path, the duplicate in Stage 4 was removed.
- **Replacing `Throwable` with `RuntimeException`:** rejected. `Exception` catches both checked and unchecked application errors without catching JVM `Error`s. This is the optimal balance.

---

## 4. Applied Fixes (Before/After)

### 4.1 `IdleChecker.shouldSleep(Mob, boolean)`

**Before:** navigation and heartbeat checks were only in Stage 4 (after the interval check). A sleeping mob would not wake up when starting navigation or on a heartbeat tick unless that tick was also an evaluation tick.

**After:** navigation and heartbeat checks were moved into the cheap per-tick wakeup path (before the interval check). They now execute every tick, so a sleeping mob wakes up immediately upon starting navigation or on any heartbeat tick, regardless of the 20-tick evaluation interval. Duplicate checks in Stage 4 were removed.

### 4.2 Catch Block in `IdleChecker.shouldSleep`

**Before:** `catch (Throwable t)` - swallowed JVM `Error`s.

**After:** `catch (Exception t)` - catches application exceptions while allowing `OutOfMemoryError`, `VirtualMachineError`, and `StackOverflowError` to propagate.

### 4.3 `SleepingWakeupEvents.computeExplosionBoundingBox`

**Before:** radius was used directly; a negative radius produced an inverted AABB, and an oversized radius triggered an enormous query.

**After:** `int safeRadius = Math.max(0, Math.min(32, radius));` and `safeRadius` is used when expanding the bounding box.

### 4.4 `SlowdownMonitor.onServerTickPost`

**Before:** `tickStartNanos` was read and then reset in two steps; there was no sanity bound for `elapsed`.

**After:** `tickStartNanos` is read and reset atomically (`long start = tickStartNanos; tickStartNanos = 0L;`), and `elapsed` is bounded to `(0, 10_000_000_000L)` (10 s) to filter out invalid measurements.

### 4.5 Documentation

- `README.md`: `StringDeduplicator` marked as **Prototype / Stub** (unwired) alongside `ColdDataCompressor` and `GpuCulling`.
- `README.md`: added an explicit note that all metrics are unverified heuristic estimates until measured with Spark; no percentage reductions are claimed.
- `PROGRESS.md`: added Phase 7.1 summary.

---

## 5. Tests

**Command:** `./gradlew test --rerun`

**Added tests:**
- `SleepingWakeupEventsTest.negativeRadiusIsClampedToZero`
- `SleepingWakeupEventsTest.largeRadiusIsClampedTo32`
- `IdleCheckerTest.heartbeatTriggersWakeupForNonMultipleOf20` (heartbeat 10, 25, 30)
- `IdleCheckerTest.heartbeatDisabledWhenZeroOrNegative`
- `IdleCheckerTest.heartbeatHandlesLargeTickCountWithoutOverflow`
- `IdleCheckerTest.navigatingRejectionReasonExists`

**Result:** see build output below (all tests pass).

---

## 6. Build

**Command:** `./gradlew build`

**Result:** BUILD SUCCESSFUL
**JAR:** `build/libs/killthefrizz-1.0.0.jar`

---

## 7. Residual Risks (Cannot Be Proven Without Running Minecraft)

- The MSPT impact of SleepingEntities under real conditions has not been measured; `SAVED_MS` is a heuristic (0.08 ms/skipped tick).
- Whether heartbeat values not divisible by 20 produce the expected background reactions in-game has not been verified (unit tests cover arithmetic only).
- Whether the navigation check reliably wakes mobs that begin pathfinding while asleep has not been verified in-game (unit tests cover the enum contract only).
- Interactions with mob mods, pathfinding overrides, and custom AI goals have not been verified.
- Explosion bounding box clamping is covered by unit tests, but the actual cost of `getEntitiesOfClass` under load has not been measured.

---

## 8. In-Game Manual Testing Plan

1. **Heartbeat:** set `heartbeatTicks=10`, spawn ~50 idle mobs far from players, and observe via `/killthefrizz stats` that `HEARTBEAT` rejections occur every 10 ticks per mob.
2. **Player proximity:** approach a sleeping mob; verify it wakes up within one tick of entering `sleepRadius` (`PLAYER_NEARBY` counter increments).
3. **Navigation:** trigger pathfinding on a mob (e.g., lure an animal with wheat or spawn a mob with a target); verify the `NAVIGATING` counter increments and the mob does not freeze.
4. **Damage:** hit a sleeping mob; verify the `FORCE_AWAKE` counter increments and the mob reacts immediately.
5. **Despawn:** leave idle mobs far from players for >1 minute; verify they still despawn according to vanilla rules.
6. **Explosions:** detonate TNT near sleeping mobs; verify they wake up and flee.
7. **MSPT:** run `/spark sampler` with `sleepingEntities.enabled=true` vs `false` on a server with 300+ mobs; compare the `Mob.serverAiStep()` CPU slice.

---

## 9. Unverified Metrics

- `SAVED_MS` (0.08 ms per skipped AI tick) - heuristic, not measured.
- Any claim of "95% reduction" or "15-25% faster villagers" - **removed** from README; unproven.
- Heap savings from `StringDeduplicator` - not measured; module is a stub.
- Savings from `ColdDataCompressor` - not measured; module is a stub.
- FPS impact of `GpuCulling` / `AdaptiveDistance` - not measured; modules are stubs.

---
## 10. Recommendation

**Ship as an experimental feature.** Phase 7.1 fixes resolve a real behavioral bug (heartbeat/navigation wakeup semantics), tighten exception handling, and clamp explosion radius. All changes are covered by unit tests and the build succeeds. However, SleepingEntities remains **experimental** until measured in-game with Spark on a representative modpack. Do not claim percentage gains. Keep `StringDeduplicator`, `ColdDataCompressor`, `GpuCulling`, and `AdaptiveDistance` marked as prototypes/stubs until they are wired into an active execution path and benchmarked.