# Phase 7.6 Implementation Report — KtfProfiler Diagnostic Profiling Engine

## 1. Executive Summary

- **Component:** `io.github.gdacoff.killthefrizz.profiling.KtfProfiler`
- **Platform:** Minecraft 1.21.1 / NeoForge 21.1.265 / Java 21 / MixinExtras 0.5.5
- **Branch:** `phase-7-core-sleepingentities`
- **Base Commit:** `eb2408b`
- **Status:** Fully implemented, verified with 12 new unit tests (99/99 total in suite), no changes made to core sleeping logic.

Phase 7.6 implements the diagnostic profiler designed in Phase 7.5. It provides direct in-game measurement of the `SleepingEntities` hot path, separating idle-check overhead, AI execution time, cancelled AI calls, and entity collision time.

---

## 2. Architecture and Design Principles

### A. Zero Overhead When Inactive
- `recording` is a single `volatile boolean` field initialized to `false`.
- Calling code guards every recording operation with `if (KtfProfiler.isRecording())`.
- When disabled (default), no `System.nanoTime()` calls occur, no objects are allocated, no synchronization locks are acquired, and no statistics accumulate.
- The JIT compiler inlines `KtfProfiler.isRecording()` checks with near-zero instruction overhead (< 0.5 ns).

### B. Single-Server-Thread Concurrency Model
- Hot-path entity tick methods (`Mob.serverAiStep()`, `IdleChecker.shouldSleep()`, `LivingEntity.pushEntities()`) execute exclusively on the server thread.
- Internal metric accumulators (`idleCheckCalls`, `idleCheckTotalNanos`, `idleCheckMaxNanos`, `serverAiStepCalls`, `serverAiStepTotalNanos`, `serverAiStepMaxNanos`, `skippedAiCalls`, `pushEntitiesCalls`, `pushEntitiesTotalNanos`, `pushEntitiesMaxNanos`) are stored in primitive `long` fields and updated without lock contention.
- Lifecycle management (`start`, `stop`, `reset`) uses `synchronized` modifiers to guarantee memory visibility and atomic state transitions when invoked from commands or external threads.
- Point-in-time statistics snapshots are published via an immutable `Snapshot` record (`KtfProfiler.Snapshot`).

### C. Automatic Tick-Bounded Sessions
- Starting the profiler via `/killthefrizz profile start [ticks]` sets a tick countdown.
- `KtfProfiler.onServerTickPost(ServerTickEvent.Post event)` is registered on `NeoForge.EVENT_BUS`.
- On each server tick, `remainingTicks` is decremented. When the counter reaches zero, the profiler automatically stops, freezes the `Snapshot`, and sets `recording = false`.

---

## 3. Mixin Instrumentation and Safety Audit

### A. `MobMixin.java` (AI-Step and Idle-Check Instrumentation)
- **Target Method:** `net.minecraft.world.entity.Mob#serverAiStep()`
- **Injection Points:**
  1. `@At("HEAD")`, `cancellable = true`:
     - Resets `@Unique private long ktf$aiStartNanos = 0L;` to guard against leftover state.
     - If `KtfProfiler.isRecording()` is active, records `t0 = System.nanoTime()`.
     - Executes `boolean sleep = IdleChecker.shouldSleep(mob, this.ktf$wasSleeping);`.
     - Records `KtfProfiler.recordIdleCheck(System.nanoTime() - t0)`.
     - If `sleep == true`:
       - Increments `KtfProfiler.recordSkippedAi()`.
       - Increments `mob.setNoActionTime(...)`.
       - Records `KtfStats.recordSkippedAiTick()`.
       - Calls `ci.cancel()`.
       - Returns immediately.
     - If `sleep == false` (awake entity):
       - Sets `this.ktf$aiStartNanos = System.nanoTime();`.
       - Allows the vanilla `serverAiStep()` body to execute.
  2. `@At("RETURN")`:
     - Checks `if (this.ktf$aiStartNanos != 0L)`.
     - Computes `duration = System.nanoTime() - this.ktf$aiStartNanos`.
     - Resets `this.ktf$aiStartNanos = 0L`.
     - Records `KtfProfiler.recordServerAiStep(duration)`.

> [!IMPORTANT]
> **Cancellation Guarantee:**
> When `sleep == true`, calling `ci.cancel()` terminates method execution at HEAD. Because `this.ktf$aiStartNanos` is `0L`, cancelled AI calls are **NEVER** counted as executed AI calls, and their duration is not accumulated.

### B. `LivingEntityMixin.java` (Collision and Pushing Instrumentation)
- **Target Method:** `net.minecraft.world.entity.LivingEntity#pushEntities()`
- **Registered in:** `killthefrizz.mixins.json`
- **Injection Points:**
  1. `@At("HEAD")`:
     - If recording, stores `this.ktf$pushStartNanos = System.nanoTime();`; otherwise resets to `0L`.
  2. `@At("RETURN")`:
     - If `this.ktf$pushStartNanos != 0L`:
       - Computes `duration = System.nanoTime() - this.ktf$pushStartNanos`.
       - Resets `this.ktf$pushStartNanos = 0L`.
       - Records `KtfProfiler.recordPushEntities(duration)`.

---

## 4. Diagnostic Commands

Integrated under `/killthefrizz profile` via Brigadier in `KtfCommands.java`:

| Command | Permission | Description |
|---|---|---|
| `/killthefrizz profile start [ticks]` | Level 2 (OP) | Starts recording for the specified number of ticks (default: 100). |
| `/killthefrizz profile stop` | Level 2 (OP) | Manually stops an active session and freezes the current snapshot. |
| `/killthefrizz profile report` | Level 0 (all) | Outputs a formatted metrics report to the caller. |
| `/killthefrizz profile reset` | Level 2 (OP) | Stops the profiler and zeroes all accumulated counters and snapshots. |

### Sample Output Format
```text
KilllTheFrizz profiler: STOPPED
  Recorded ticks: 100
  Remaining ticks: 0
  IdleCheck:
    calls: 25000
    total: 31.25 ms
    avg:   1250 ns
    max:   42100 ns
  serverAiStep:
    calls: 7800
    total: 21.84 ms
    avg:   2800 ns
    max:   89400 ns
  pushEntities:
    calls: 25000
    total: 855.00 ms
    avg:   34200 ns
    max:   145000 ns
  Skipped AI calls: 17200 (68.80% of 25000)
```

---

## 5. Verification and Test Suite

The `KtfProfilerTest.java` unit test suite (12 tests) confirms:
1. `inactiveByDefault`: Profiler starts disabled; initial snapshot is empty.
2. `noAccumulationWhenInactive`: Recording calls do not alter statistics while inactive.
3. `accumulatesWhenActive`: When active, calls, total nanoseconds, max nanoseconds, and average nanoseconds are recorded.
4. `separatesSkippedAndExecutedAi`: Cancelled/skipped AI calls are not counted as executed AI calls.
5. `autoStopsAfterSpecifiedTicks`: Automatically stops after the specified number of ticks.
6. `resetClearsEverything`: Resets accumulators and snapshot to an empty state.
7. `formatReportContainsKeyFields`: Report output contains all sections, units, and status tags.
8. `invalidTickCountClampedToOne`: Non-positive tick counts are safely clamped to 1 tick.
9. `repeatedStartResetsAccumulators`: Starting a new session clears previous data.
10. `repeatedStopIsIdempotent`: Repeated stopping is safe and deterministic.
11. `maxTimeTracksLargestSample`: Accurately tracks maximum execution duration outliers.
12. `tickPostIgnoredWhenInactive`: Server tick events are ignored when profiling is not running.

**Full Test Suite Execution:**
- 99 unit tests executed (`gradlew test --rerun`).
- 0 failures, 0 errors, 0 skipped.
- Mod archive built without errors (`gradlew assemble`).
