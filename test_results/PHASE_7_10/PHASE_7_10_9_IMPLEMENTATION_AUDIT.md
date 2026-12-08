# Phase 7.10.9.1 — Repository Source Code & Implementation Audit

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Audit Target:** `io.github.gdacoff.killthefrizz.collision.CollisionThrottler` and Mixin integration  
**Audit Scope:** Source of truth, constants, stagger math, config gating, and bytecode verification.  

---

## 1. Executive Summary

Phase 7.10.9.1 conducted a strict source-code and bytecode inspection of the `CollisionThrottler` implementation in `KilllTheFrizz`.

### Key Audit Findings:
1. **Movement Threshold Calibration Discrepancy Resolved:**
   - The initial prototype specification documented `STATIONARY_VELOCITY_SQR = 0.0009` ($0.03\text{ blocks/tick}$).
   - In dense livestock pens, mutual collision pushing imparts micro-impulses of $\sim 0.05\text{ blocks/tick}$ ($v^2 \approx 0.0025 > 0.0009$), causing 100% of cows to bypass the throttler.
   - The threshold was recalibrated to `STATIONARY_VELOCITY_SQR = 0.04` ($0.20\text{ blocks/tick}$ — standard Minecraft entity walking speed).
   - Bytecode verification (`javap`) confirms that the compiled `CollisionThrottler.class` and production-test JAR contain `ldc2_w 0.04d`.
   - `PHASE_7_10_5_IMPLEMENTATION.md` retained an outdated code snippet, whereas `PHASE_7_10_CAMPAIGN_FINAL_REPORT.md` and actual source code accurately reflect `v² > 0.04`.
2. **Stagger Math Correctness:**
   - The formula `Math.floorMod((long) entity.tickCount + entity.getId(), 2) == 0` mathematically guarantees partitioning consecutive entity IDs and consecutive ticks into alternating 50% groups without 32-bit integer overflow.
3. **Config Gating & Benchmark Isolation:**
   - `CollisionThrottler.shouldPushEntities` evaluates three conditions:
     1. `KtfConfig.getEffectiveCommon().enabled()` (master toggle).
     2. `!KtfConfig.isAutoDisabled()` (slowdown monitor protection).
     3. `KtfConfig.getEffectiveServer().sleepingEnabled()` (server toggle controlled by preset).
   - Under the `OFF` preset, `sleepingEnabled == false`, ensuring 100% full-rate vanilla collision execution.
   - Under the `SAFE` preset, `sleepingEnabled == true`, activating `CollisionThrottler`.
   - Workload 1 (250 pure cows) isolates `CollisionThrottler` from `VillagerBrainThrottler`, whereas Workload 2 (mixed population) evaluates the combined synergistic effect of both features.

---

## 2. Source-of-Truth Summary Table

| Artifact | Location | Parameter / Code | Value | Status |
|:---|:---|:---|:---|:---:|
| **Source Code** | `src/main/.../CollisionThrottler.java` (L33) | `STATIONARY_VELOCITY_SQR` | `0.04` ($0.20^2$) | **ACTIVE SOURCE** |
| **Compiled Bytecode** | `build/.../CollisionThrottler.class` | `ldc2_w #73 // double 0.04d` | `0.04` | **VERIFIED BY JAVAP** |
| **Unit Test Code** | `src/test/.../CollisionThrottlerTest.java` (L17) | `STATIONARY_VELOCITY_SQR` | `0.04` ($0.19^2 \le 0.04 < 0.21^2$) | **PASSING (4/4)** |
| **Unit Test Comment** | `src/test/.../CollisionThrottlerTest.java` (L39) | Comment text | `0.029 stationary, 0.031 moving` | **DOC DRIFT (cosmetic)** |
| **Report 7.10.5** | `PHASE_7_10_5_IMPLEMENTATION.md` (L33) | Markdown code block | `0.0009` | **STALE SNIPPET** |
| **Final Report** | `PHASE_7_10_CAMPAIGN_FINAL_REPORT.md` | Executive summary | `v² > 0.04` | **ACCURATE** |
| **Player Proximity** | `CollisionThrottler.java` (L36) | `PLAYER_PROXIMITY` | `6.0` blocks | **ACTIVE SOURCE** |
| **Stagger Period** | `CollisionThrottler.java` (L39) | `STAGGER_PERIOD` | `2` (10 Hz) | **ACTIVE SOURCE** |

---

## 3. Mathematical & Runtime Stagger Analysis

### 3.1 Cadence Expression
```java
long phase = (long) entity.tickCount + entity.getId();
return Math.floorMod(phase, STAGGER_PERIOD) == 0;
```

### 3.2 Invariant Verification:
1. **Overflow Safety:** `entity.tickCount` is a 32-bit integer. Casting `(long) entity.tickCount` promotes `(long) tickCount + id` to 64-bit integer arithmetic. Taking modulo 2 cannot wrap around or flip sign.
2. **Negative Value Handling:** Java's `Math.floorMod(x, 2)` yields strictly non-negative outputs $[0, 1]$ even if `phase < 0` (unlike the `%` operator, which returns $[-1, 0]$ for negative dividends).
3. **Spatial Distribution by Entity ID:**
   Because entity IDs are generated sequentially (`AtomicInteger` in `Entity.nextEntityId()`), neighboring entities in a newly spawned group have alternating IDs ($k, k+1, k+2, \dots$).
   On any given tick $t$:
   $$\text{phase}_k = t + k, \quad \text{phase}_{k+1} = t + k + 1$$
   Exactly one is even and the other is odd. Consequently, 50% of a dense cluster executes `pushEntities()` while the remaining 50% skips.
4. **Temporal Alternation:**
   On tick $t+1$, the evaluated partition flips completely:
   $$\text{phase}_k(t+1) = t + 1 + k = \text{phase}_k(t) + 1$$
   No entity skips collision checks for more than 1 consecutive tick (50 ms max delay).

---

## 4. Config Gating & Preset Isolation Audit

### 4.1 Implementation Code
```java
if (!KtfConfig.getEffectiveCommon().enabled() || KtfConfig.isAutoDisabled()
        || !KtfConfig.getEffectiveServer().sleepingEnabled()) {
    return true;
}
```

### 4.2 Configuration State Comparison

| Feature / Setting | Preset: `OFF` | Preset: `SAFE` | Notes |
|:---|:---:|:---:|:---|
| **Global Master Switch (`enabled`)** | `true` (file) | `true` (file) | Preset-independent |
| **`sleepingEnabled`** | `false` | `true` | Controls SleepingEntities and CollisionThrottler |
| **`CollisionThrottler`** | **DISABLED (100% rate)** | **ENABLED (10 Hz cadence)** | Bypasses throttling in OFF |
| **`VillagerBrainThrottler`** | `false` | `true` | Throttles villager Brain in SAFE |
| **`squeezerEnabled`** | `false` | `true` | Data attachment memory deduplication |
| **`autoDisabled`** | Monitored | Monitored | Fail-open on server TPS degradation |

### 4.3 Benchmark Isolation Assessment
* **Workload 1 (250 Cows in a 5x5 Pen):**
  - Mobs: pure livestock. Zero villagers $\to$ `VillagerBrainThrottler` never triggers.
  - Player position: 10 blocks away (inside `sleepRadius = 48/64`) $\to$ cows remain awake; `SleepingEntities` does not skip their AI.
  - **Verdict:** Workload 1 provides a **clean, isolated measurement of `CollisionThrottler`**.
* **Workload 2 (Mixed 200: 40 Villagers + 160 Animals):**
  - Villagers run `VillagerBrainThrottler` under SAFE.
  - Cows/pigs/sheep run `CollisionThrottler` under SAFE.
  - **Verdict:** Workload 2 is a **composite multi-feature benchmark** measuring the combined synergistic effect of AI and collision optimizations.
