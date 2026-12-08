# Phase 7.1 — Final Code Review & Functional Verification

**Project:** KilllTheFrizz
**Version:** 1.0.0
**Platform:** Minecraft 1.21.1, NeoForge 21.1.265, Java 21
**Branch:** `phase-7-core-sleepingentities`
**Base Commit:** `04458f3` (Phase 7: fix core timing and reduce sleeping entity checks)
**Reviewer Role:** Senior Java / Minecraft NeoForge Engineer & Independent Reviewer
**Audit Date:** 2026-11-01

---

## 1. Git State Before and After Audit

### Initial State
- **Current branch:** `phase-7-core-sleepingentities`
- **HEAD:** `04458f3 Phase 7: fix core timing and reduce sleeping entity checks`
- **Working tree before audit:** contained Phase 7 changes.

### Final Working Copy State
- **Current branch:** `phase-7-core-sleepingentities` (branch was not switched; no rebase/reset performed)
- **File status (`git status -s`):**
  - `M PROGRESS.md` — updated phase history and Phase 7.1 summary.
  - `M README.md` — updated component statuses and metric disclaimers.
  - `M src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java` — fixed fast-check logic, heartbeat, and exception catching.
  - `M src/main/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEvents.java` — sanitized explosion AABB radius `[0, 32]`.
  - `M src/main/java/io/github/gdacoff/killthefrizz/util/SlowdownMonitor.java` — added atomicity and timing anomaly protection.
  - `M src/test/java/io/github/gdacoff/killthefrizz/sleeping/IdleCheckerTest.java` — added unit tests for independent heartbeat and navigation.
  - `M src/test/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEventsTest.java` — added unit tests for explosion AABB bounds.
  - `?? PHASE_7_1_AUDIT_REPORT.md` — untracked intermediate audit report.
  - `?? PHASE_7_1_FINAL_REVIEW.md` — final review document (this file).
  - `?? <user-audit-requirements>.md` — user-provided audit requirements file (preserved unchanged).
- **Whitespace and encoding check (`git diff --check`):** completed, 0 issues. No BOM characters (`\xef\xbb\xbf`) or trailing whitespace present.
- **Git actions:** `git commit` and `git push` were **NOT executed** in strict compliance with safety rules.

---

## 2. List of Reviewed Files

| File | Purpose / Role | Review Status |
|---|---|---|
| [`IdleChecker.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java) | Central module for entity sleep eligibility, two-tier check, forced wakeup timers | **Reviewed and fixed** |
| [`MobMixin.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/mixin/MobMixin.java) | Injection into `serverAiStep(CallbackInfo)` at `HEAD`, AI tick skipping, preserving vanilla `noActionTime` increment | **Reviewed, no issues** |
| [`SleepingWakeupEvents.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEvents.java) | External world event handlers (damage, nearby block break, explosion detonation, mounting) | **Reviewed and fixed** |
| [`RejectionReason.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/sleeping/RejectionReason.java) | Diagnostic enum for sleep rejection reasons | **Reviewed, consistent** |
| [`SlowdownMonitor.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/util/SlowdownMonitor.java) | Server tick (MSPT) monitor between `ServerTickEvent.Pre` and `Post`, overload protection | **Reviewed and fixed** |
| [`KtfConfig.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/config/KtfConfig.java) | NeoForge config specification (server/client), defaults, presets | **Reviewed, no issues** |
| [`KillTheFrizz.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/KillTheFrizz.java) | Mod entrypoint, FML and NeoForge event bus registration | **Reviewed, no issues** |
| [`KtfStats.java`](file:///C:/Users/gdacoff/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/stats/KtfStats.java) | Atomic metrics (`SKIPPED_AI_TICKS`, `CURRENT_TICK_SLEEPING`, `SAVED_MS`) | **Reviewed, no issues** |
| [`IdleCheckerTest.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/test/java/io/github/gdacoff/killthefrizz/sleeping/IdleCheckerTest.java) | IdleChecker unit tests: heartbeat, navigation, intervals | **Reviewed, tests added** |
| [`SleepingWakeupEventsTest.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/test/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEventsTest.java) | Unit tests for explosion bounding AABB computation | **Reviewed, tests added** |
| [`SlowdownMonitorTest.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/test/java/io/github/gdacoff/killthefrizz/util/SlowdownMonitorTest.java) | Unit tests for latency thresholds and auto-disable | **Reviewed, no issues** |
| [`README.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/README.md) | Project documentation, subsystem statuses, benchmark disclaimers | **Reviewed and updated** |
| [`PROGRESS.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PROGRESS.md) | Development phase log | **Reviewed (46 lines, limit < 50)** |

---
## 3. Defects and Potential Issues Found

During the independent audit of Phase 7 and 7.1, the following defects and risks were identified:

### 1. Heartbeat Blocked by Re-evaluation Interval (Critical Logic Defect — Fixed)
- **Issue:** In Phase 7, the `heartbeat` check was placed in the expensive check stage (Stage 4), which was only called when `!wasSleeping || isEvalTick` (once every 20 ticks staggered by ID).
- **Consequence:** If `heartbeatTicks` was configured to a number not divisible by 20 (e.g., 10, 25, 30), the condition `(tickCount + id) % heartbeat == 0` on non-eval ticks was **never evaluated**, because the early return `if (wasSleeping && !isEvalTick) return true;` triggered first.
- **Fix:** Moved the heartbeat check to Tier 1 (cheap per-tick checks) strictly **before** `if (wasSleeping && !isEvalTick)`. Removed the duplicate check from Stage 4.

### 2. Navigation Wakeup Delay (Logic Defect — Fixed)
- **Issue:** The `!mob.getNavigation().isDone()` check was positioned below the interval early exit.
- **Consequence:** If a sleeping mob was assigned a new movement path (e.g., from an external stimulus or command), it remained asleep for up to 19 ticks (until the next `isEvalTick`), causing a visible reaction lag (the mob appeared frozen for up to 1 second).
- **Fix:** Moved `!mob.getNavigation().isDone()` into Tier 1 before the interval early exit. When an active path appears, the mob wakes up on the same tick.

### 3. Overly Broad `catch (Throwable)` (Reliability Defect — Fixed)
- **Issue:** In `IdleChecker.shouldSleep`, the `try` block caught `Throwable`.
- **Consequence:** The mod suppressed critical JVM system failures (`VirtualMachineError`, `OutOfMemoryError`, `StackOverflowError`), leaving the server in a silent unstable state.
- **Fix:** Narrowed the catch clause to `catch (Exception t)`. Fatal JVM errors now propagate unhindered.

### 4. Unclamped Explosion AABB Radius (Safety Defect — Fixed)
- **Issue:** In `SleepingWakeupEvents.computeExplosionBoundingBox`, the `radius` config parameter was not sanitized.
- **Consequence:** Negative radius values (misconfiguration) could produce inverted or collapsed AABBs, while extremely large values (e.g., 500) could expand the AABB across millions of blocks, causing a server micro-freeze during `level.getEntitiesOfClass(...)`.
- **Fix:** Clamped radius strictly to a safe range: `int safeRadius = Math.max(0, Math.min(32, radius));`.

### 5. Timing Measurement Desync Risk in `SlowdownMonitor` (Reliability Defect — Fixed)
- **Issue:** The `tickStartNanos` variable was read and cleared separately, and the `elapsed` delta was not sanity-checked.
- **Consequence:** If `ServerTickEvent.Pre` was skipped (e.g., if another mod cancelled the tick) or during a long STW GC pause (>10 seconds), an anomalous MSPT could enter the stats and falsely trigger auto-disable protection.
- **Fix:** Implemented atomic read-and-reset (`long start = tickStartNanos; tickStartNanos = 0L;`) and outlier filtering `if (elapsed > 0 && elapsed < 10_000_000_000L)`.

### 6. Hidden Windows UTF-8 BOM Characters (Build Defect — Fixed)
- **Issue:** Some files contained the `\xef\xbb\xbf` byte order mark, causing `illegal character: '\ufeff'` errors during `javac` compilation.
- **Fix:** Stripped BOM from all modified files.

### 7. Architectural Note: Manual `noActionTime` Increment (Potential Integration Risk)
- **Analysis:** Vanilla `Mob.serverAiStep()` increments `noActionTime++` in its body. When cancelling the method at `HEAD`, the mod must compensate for this increment; otherwise mobs never despawn.
- **Potential risk:** If a third-party optimization mod is present in a modpack and also modifies `serverAiStep` or despawn logic, a double increment of `noActionTime` could occur. No conflicts were observed in the baseline NeoForge 21.1.265 environment, but this aspect requires verification in large modpacks.

---

## 4. Heartbeat Verification

### Implementation Analysis
In [`IdleChecker.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java#L89-L93), the logic is implemented as follows:
```java
int heartbeat = serverCfg.heartbeatTicks();
if (heartbeat > 0 && Math.floorMod((long) mob.tickCount + mob.getId(), (long) heartbeat) == 0) {
    KtfStats.recordRejection(RejectionReason.HEARTBEAT);
    return false;
}
```

### Requirements Verification
1. **Execution order:** The check is placed in the cheap per-tick checks section (Tier 1) **before** the interval early exit `if (wasSleeping && !isEvalTick) return true;`. This guarantees that a sleeping mob will wake up on its scheduled heartbeat tick.
2. **Wakeup semantics:** The method returns `false`, causing `MobMixin` to execute:
   ```java
   boolean sleep = IdleChecker.shouldSleep(mob, this.ktf$wasSleeping);
   this.ktf$wasSleeping = sleep; // becomes false
   if (sleep) { ... ci.cancel(); }
   ```
   `ci.cancel()` is **not** called, and vanilla `serverAiStep()` runs a full AI planning and update cycle.
3. **Arithmetic safety:**
   - Division-by-zero prevention: `heartbeat > 0` strictly rejects zero and negative values.
   - 32-bit integer overflow protection: the sum is cast to `(long) mob.tickCount + mob.getId()`. Even at `tickCount == Integer.MAX_VALUE`, no arithmetic overflow occurs.
   - Negative ID correctness: `Math.floorMod` returns a strictly non-negative remainder, unlike the standard `%` operator.
4. **Unit tests:** [`IdleCheckerTest.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/test/java/io/github/gdacoff/killthefrizz/sleeping/IdleCheckerTest.java#L112-L149) covers:
   - Heartbeat values not divisible by 20 (10, 25, 30);
   - Disabled heartbeat (`0` and negative values);
   - Resilience to extreme `tickCount` values (`Integer.MAX_VALUE`).

---

## 5. Navigation Wakeup Verification

### Lifecycle Analysis in Minecraft 1.21.1
- When `Mob.serverAiStep()` is skipped, `Mob.tick()` and `LivingEntity.tick()` continue to be invoked normally every tick.
- Entity navigation (`mob.getNavigation()`) updates and retains its state.
- When an entity receives an external stimulus (e.g., player hit, aggro on an enemy, food temptation, or a scripted command), path assignment (`moveTo(...)`) is invoked, setting `mob.getNavigation().isDone()` to `false`.

### Mechanism Verification in Code
In [`IdleChecker.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java#L85-L88):
```java
if (!mob.getNavigation().isDone()) {
    KtfStats.recordRejection(RejectionReason.NAVIGATING);
    return false;
}
```
1. **Immediate reaction:** The check is located on line 85, strictly before line 98 (`if (wasSleeping && !isEvalTick)`). As soon as the navigator reports an active path, `shouldSleep` immediately returns `false`.
2. **Exiting sleep mode:** In `MobMixin`, `this.ktf$wasSleeping` is updated to `false`, `ci.cancel()` is not invoked, and the mob immediately begins executing its navigation step.
3. **No dependency on cancelled AI:** `mob.getNavigation().isDone()` reflects navigator state rather than `serverAiStep()` execution. Thus, a sleeping mob cannot get trapped in a deadlock where "AI is cancelled -> navigation does not update -> mob never wakes up".
4. **Enum contract:** The presence and immutability of the `RejectionReason.NAVIGATING` constant are asserted in unit tests.

---
## 6. Explosion Wakeup Verification

### Implementation Analysis
In [`SleepingWakeupEvents.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEvents.java#L51-L98):
```java
public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
    Level level = event.getLevel();
    if (level == null) return;

    for (Entity entity : event.getAffectedEntities()) {
        if (entity instanceof Mob mob) {
            IdleChecker.wakeUp(mob, 40);
        }
    }

    List<BlockPos> blocks = event.getAffectedBlocks();
    if (blocks != null && !blocks.isEmpty()) {
        int radius = KtfConfig.getEffectiveServer().blockChangeWakeRadius();
        AABB box = computeExplosionBoundingBox(blocks, radius);
        if (box != null) {
            for (Mob mob : level.getEntitiesOfClass(Mob.class, box)) {
                IdleChecker.wakeUp(mob, 40);
            }
        }
    }
}
```

### Requirements Verification
1. **Two-tier wakeup:**
   - Entities from `event.getAffectedEntities()` (directly damaged or pushed by the explosion) are woken directly without spatial queries.
   - Entities near destroyed blocks are queried via a single unified AABB.
2. **Radius clamping:**
   In `computeExplosionBoundingBox`:
   ```java
   int safeRadius = Math.max(0, Math.min(32, radius));
   ```
   Eliminates the risk of corrupting AABB geometry with negative values or overloading the server with giant bounding boxes.
3. **Wakeup idempotency:** Repeated calls to `IdleChecker.wakeUp(mob, 40)` simply update the timestamp in `WAKE_TIMERS` (`gameTime + 40`), avoiding memory leaks or GC pressure.
4. **Unit tests:** [`SleepingWakeupEventsTest.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/test/java/io/github/gdacoff/killthefrizz/sleeping/SleepingWakeupEventsTest.java#L71-L96) confirms clamping correctness: `-10 -> 0`, `1000 -> 32`.

---

## 7. SlowdownMonitor Verification

### Implementation Analysis
In [`SlowdownMonitor.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/main/java/io/github/gdacoff/killthefrizz/util/SlowdownMonitor.java#L39-L58):
```java
public static void onServerTickPre(ServerTickEvent.Pre event) {
    tickStartNanos = System.nanoTime();
}

public static void onServerTickPost(ServerTickEvent.Post event) {
    long start = tickStartNanos;
    tickStartNanos = 0L;
    if (start != 0L) {
        long elapsed = System.nanoTime() - start;
        if (elapsed > 0 && elapsed < 10_000_000_000L) { // sanity bound < 10s
            double mspt = elapsed / 1_000_000.0;
            evaluate(mspt);
        }
    }
    publishStats();
}
```

### Requirements Verification
1. **Measurement purity:** Measuring the interval between `ServerTickEvent.Pre` and `Post` captures pure server CPU processing time (ticking worlds, entities, chunks), completely excluding the `Thread.sleep()` that maintains fixed 20 TPS.
2. **State atomicity:** Resetting `tickStartNanos = 0L` immediately upon reading guarantees that no measurement can be processed twice if `Post` fires redundantly.
3. **System clock and stall protection:** The condition `elapsed > 0 && elapsed < 10_000_000_000L` protects the monitor from negative deltas and multi-second stalls (STW GC, large chunk generation).
4. **Threshold correctness:**
   - Slow tier: MSPT > 45 ms for 100 consecutive ticks -> automatic mod disable (`autoDisabled = true`).
   - Recovery: MSPT < 30 ms for 200 consecutive ticks -> automatic re-enable.
   - Thresholds are tested and verified in [`SlowdownMonitorTest.java`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/src/test/java/io/github/gdacoff/killthefrizz/util/SlowdownMonitorTest.java).

---

## 8. Test Results

A full test suite run was executed via:
```bash
./gradlew test --rerun-tasks
```

### Summary
- **Total tests:** 87
- **Passed:** 87 (100%)
- **Failed:** 0
- **Errors:** 0
- **Skipped:** 0

### Breakdown by Test Suite

| Test Class | Test Count | Result | Duration |
|---|---|---|---|
| `AdaptiveDistanceTest` | 17 | PASSED | 0.028s |
| `KtfConfigTest` | 18 | PASSED | 0.446s |
| `GpuCullingTest` | 4 | PASSED | 0.003s |
| `IdleCheckerTest` | 17 | PASSED | 0.019s |
| `SleepingWakeupEventsTest` | 7 | PASSED | 0.067s |
| `GigabyteSqueezerTest` | 17 | PASSED | 0.066s |
| `SlowdownMonitorTest` | 7 | PASSED | 0.007s |
| **TOTAL** | **87** | **ALL PASSED** | **0.636s** |

---

## 9. Build Results

The release binary artifact was built via:
```bash
./gradlew build
```

### Execution Output
- **Build status:** `BUILD SUCCESSFUL in 639ms`
- **Task count:** 7 actionable tasks (1 executed, 6 up-to-date)
- **Target artifact:**
  [`build/libs/killthefrizz-1.0.0.jar`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/build/libs/killthefrizz-1.0.0.jar)
- **Artifact size:** 75,732 bytes (75.7 KB)
- **Archive contents:** compiled mod classes, generated NeoForge metadata (`META-INF/neoforge.mods.toml`), Mixin configuration (`killthefrizz.mixins.json`).

---

## 10. Documentation Review

### 1. [`README.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/README.md)
- **`StringDeduplicator` status:** Corrected from `Stable` to `Prototype / Stub (Unconnected)`. The description honestly states: *"Experimental, unconnected — not wired into the live allocation path."*
- **Removal of unverified claims:** Speculative gain claims ("95% reduction in entity overhead", "15-25% faster villager processing") were completely removed.
- **`SAVED_MS` metric:** Explicitly accompanied by a disclaimer stating that it is a calculated heuristic estimate (`0.08 ms` per skipped tick), not measured server time.
- **Profiling recommendations:** Added a section explicitly urging users to verify performance using Spark (`/spark sampler`).

### 2. [`PROGRESS.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PROGRESS.md)
- Documented the successful completion of Phase 7.1 with a summary of key fixes (`IdleChecker`, `SleepingWakeupEvents`, `SlowdownMonitor`).
- Total file length is 46 lines, strictly within the project guideline (< 50 lines).

---

## 11. Unverified Scenarios

The following aspects **cannot be exhaustively verified by unit tests** without running a live Minecraft 1.21.1 instance and require field testing:

1. **Natural vanilla despawn (`noActionTime`):**
   - *Scenario:* A mob falls asleep >32 blocks away from a player in Survival mode.
   - *What to verify:* Whether `noActionTime` increments up to the 600–800 tick threshold and triggers the standard probabilistic mob despawn algorithm.
2. **Interaction with third-party AI mods:**
   - *Scenario:* Installing mods with complex AI (e.g., Alex's Mobs, MineColonies, MCA Reborn).
   - *What to verify:* Whether custom entities use their own navigation controllers bypassing `Mob.getNavigation()`, which could theoretically delay wakeup.
3. **Field MSPT measurement on loaded farms with Spark:**
   - *Scenario:* Spawning 250+ cows in a confined pen.
   - *What to verify:* Run `/spark sampler` for 3 minutes with `sleepingEntities.enabled=true` and compare against `false`. Verify there are no spikes when a player wakes the crowd.
4. **Dimension changes for sleeping mobs:**
   - *Scenario:* A sleeping entity is pushed into a Nether or End portal.
   - *What to verify:* Proper cleanup of wakeup timers and clean initialization in the target dimension.

---
## 12. Final Verdict

### Verdict: **READY WITH KNOWN LIMITATIONS** (Recommended for commit to branch `phase-7-core-sleepingentities`)

### Justification:
1. **Technical correctness:** All confirmed Phase 7 architectural findings (heartbeat desync, navigation delay, JVM error suppression, unclamped explosion AABB, MSPT timer glitches) are fully resolved via minimal targeted patches without side effects.
2. **Build and test quality:** All 87 unit tests pass with 100% success. The JAR builds without errors or warnings (other than standard Java deprecation in Forge config).
3. **Documentation honesty:** Documentation has been stripped of unverified marketing claims; inactive prototypes are honestly labeled; all numerical resource-saving figures are marked as heuristic estimates.
4. **Limitations:** Final MSPT savings figures and despawn behavior on large modpacks require confirmation in live gameplay with Spark prior to a public 1.0.0 release.

> [!IMPORTANT]
> In accordance with safety policy, `git commit` and `git push` were not executed. The repository is ready for the project owner to commit the changes.