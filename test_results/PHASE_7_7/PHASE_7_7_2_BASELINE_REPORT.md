# Phase 7.7.2 Baseline Configuration Report: Runtime Environment

## 1. Executive Summary

- **Project:** KillTheFrizz
- **Phase:** Phase 7.7.2 — Runtime Performance Validation and Bottleneck Optimization
- **Environment:**
  - Minecraft 1.21.1
  - NeoForge 21.1.265
  - Java 21 (Eclipse Temurin 21.0.6+7-LTS)
  - Dedicated server (`test-environment/server/`, JVM: `-Xms4G -Xmx4G -XX:+UseG1GC`)
  - Spark 1.10.124 and KtfProfiler
- **Git Context:**
  - Active branch: `phase-7-core-sleepingentities`
  - Base commit: `eb2408b feat(sleeping): complete Phase 7.1 hardening and audit`
  - Current working state: Phase 7.7.1 awake hot-path optimization implemented and verified
- **Verification Status:**
  - Full test suite: **114/114 passed (100%)**, 0 failures, 0 errors.
  - Gradle compilation: UP-TO-DATE, configuration cache active.

---

## 2. Active Baseline Optimization Configuration

As of Phase 7.7.1, the active server configuration under `Preset.SAFE` is as follows:

| Parameter | Config Value | Source / Origin |
|---|---|---|
| `common.enabled` | `true` | Preset SAFE |
| `common.preset` | `SAFE` | `killthefrizz-common.toml` |
| `sleepingEntities.enabled` | `true` | Preset SAFE |
| `sleepingEntities.sleepRadius` | `64` | Preset SAFE |
| `sleepingEntities.heartbeatTicks` | `20` | Preset SAFE |
| `sleepingEntities.recentDamageWakeTicks` | `100` | Default / Preset SAFE |
| `sleepingEntities.blockChangeWakeRadius` | `2` | Default / Preset SAFE |
| `sleepingEntities.maxIdleVelocity` | `0.03` blocks/tick | Default (`maxIdleVelocitySqr = 0.0009`) |
| `sleepingEntities.skipBabies` | `true` | Default / Preset SAFE |
| `sleepingEntities.skipTamedAndLeashed` | `true` | Default / Preset SAFE |
| `sleepingEntities.awakeEvalInterval` | `16` ticks (`& 15`) | Hardcoded hot-path limit in `IdleChecker` |
| `sleepingEntities.staggerInterval` | `20` ticks (`% 20`) | Hardcoded sleeping re-evaluation in `IdleChecker` |

---

## 3. Established Baseline Metrics (Pre-Optimization and Post-7.7.1)

Below is the verified empirical baseline established during Phases 7.6.1 and 7.7.1:

| Benchmark Scenario | Version / Mode | MSPT Median | MSPT P95 | IdleCheck Calls / 1300t | Mean IdleCheck Latency | Mean pushEntities Latency | Skipped AI (%) |
|---|---|---|---|---|---|---|---|
| **250 cows in pen** | **OFF** (Phase 7.6.1, Mode A) | **4.20 ms** | **4.87 ms** | 0 (disabled) | - | - | 0.0% |
| **250 cows in pen** | **SAFE pre-7.7.1** (Mode C) | **3.70 ms** | **4.65 ms** | 322,211 | 231 ns | 2,363 ns | 14.89% |
| **250 cows in pen** | **SAFE + Phase 7.7.1** | **3.47 ms** | **4.20 ms** | 318,176 | 71 ns | 1,947 ns | 1.49% |
| **100 scattered cows** | **SAFE + Phase 7.7.1** | **1.60 ms** | **1.87 ms** | 130,467 | 61 ns | 219 ns | 0.0% (wandering) |
| **100 villagers** | **SAFE + Phase 7.7.1** | **4.67 ms** | **5.67 ms** | 129,501 | 67 ns | 325 ns | 0.0% (blacklisted) |

---

## 4. Integrity and Preservation Guarantees

1. **User working tree:** all untracked artifacts (`PHASE_7_*.md`, `docs/`, `results/`, `tools/`) are strictly preserved.
2. **Benchmark data:** existing historical JSON files in `results/` are preserved unchanged.
3. **Test invariants:** all subsequent optimizations must preserve 100% passing across all 114 existing unit tests.
