# Phase 7.2 — Field Validation Test Plan

**Project:** KilllTheFrizz  
**Module:** `SleepingEntities` (Core Hardening Phase 7.1)  
**Platform:** Minecraft 1.21.1, NeoForge 21.1.265, Java 21  
**Base Commit:** `eb2408b` (`feat(sleeping): complete Phase 7.1 hardening and audit`)  
**Current Branch:** `phase-7-core-sleepingentities`  
**Date:** 2026-11-02  

---

## 1. Introduction and Phase 7.2 Objectives

During Phase 7 and Phase 7.1, the `SleepingEntities` module was hardened at the source-code level:
- Navigation check (`!mob.getNavigation().isDone()`) and heartbeat were moved to the fast path (Tier 1) before the 20-tick interval.
- Exception catching was narrowed from `Throwable` to `Exception`.
- Explosion radius was clamped to `[0, 32]`.
- Timing measurement risks in `SlowdownMonitor` were resolved.
- 87 of 87 unit tests pass with 100% success.

However, JUnit unit tests **do not reproduce the live Minecraft tick loop**, collision physics, Pathfinder navigation, vanilla despawn cycles, or real MSPT/FPS impact.

**Phase 7.2 Goal:**
Deploy a reproducible test infrastructure for field testing Phase 7.1 directly in a Minecraft 1.21.1 / NeoForge 21.1.265 environment without modifying user worlds.

---

## 2. Test Environment Architecture and Isolation

To prevent corrupting user worlds and settings (specifically saves in `run/saves/`):

1. **Isolated Server (`test-environment/server/`):**
   - Dedicated test server working directory isolated from `run/`.
   - Separate `server.properties` with superflat world `world_benchmark`, fixed seed (`133742`), disabled synchronous chunk disk writes (`sync-chunk-writes=false`), and port 25565.
   - Auto-generated startup scripts `start_benchmark_server.bat` and `start_benchmark_server.sh`.
2. **Spark Profiler:**
   - For objective server tick measurement, the official Spark agent for NeoForge 1.21.1 (`spark-1.10.124-neoforge.jar`) is integrated into `test-environment/server/mods/`.
3. **Separate Configuration Presets:**
   - `SAFE` mode: `killthefrizz-server-safe.toml` (`sleepingEntities.enabled = true`, `sleepRadius = 16`, `heartbeatTicks = 100`).
   - `OFF` mode (Baseline): `killthefrizz-server-off.toml` (`sleepingEntities.enabled = false`).
   - Switching between modes is automated via `setup_test_environment.py [safe|off]`.

---

## 3. Testing Boundaries (Automation vs Manual Effort)

| Area | Verification Method | What Is Verified |
|---|---|---|
| **Environment and build** | 100% Automated (`verify_environment.py`) | Java 21, Git branch, JAR build, port availability, JUnit tests. |
| **Statistics collection and parsing** | 100% Automated (`parse_benchmark_results.py`) | Calculation of Mean, Median (P50), P95, P99, Min, Max, StDev, CSV/JSON export. |
| **Load benchmark (250 cows)** | Semi-automated (Script + Manual run) | 1200-tick warmup, 1200-tick measurement in SAFE and OFF modes. |
| **Despawn logic (Natural Despawn)** | Manual in-game scenario | Verification of `noActionTime > 600` accumulation and despawning at 32–128 blocks. |
| **Trigger wakeups** | Manual in-game scenario | Player proximity, TNT explosion, arrow damage, wheat navigation. |
| **Mob persistence** | Manual in-game scenario | Name tags, leads, `PersistenceRequired` tag. |
| **Dimension changes and third-party AI** | Manual in-game scenario | Nether portal, entity blacklist. |

---

## 4. Functional Scenario Coverage (9 Scenarios)

1. **Natural Despawn:** hostile mobs at 32–128 blocks distance must despawn naturally.
2. **Player Proximity Wakeup:** sleeping mobs within a 16-block radius must wake up on the same tick.
3. **Navigation Wakeup:** a sleeping mob with an assigned movement path must begin moving immediately.
4. **Explosion Wakeup:** an explosion must wake all mobs in the blast radius and affected blocks bounding box.
5. **Named Mob Persistence:** mobs with `CustomName` never despawn.
6. **Leashed Mob Persistence:** leashed mobs are excluded from sleep and do not break leads.
7. **PersistenceRequired Protection:** mobs with `PersistenceRequired: 1b` do not despawn.
8. **Dimension Change:** passing through a portal does not cause crashes or hangs.
9. **Third-party AI / Blacklist:** bosses and non-`minecraft:` namespace entities do not sleep by default.

---

## 5. Phase 7.2 Acceptance Criteria

1. **Infrastructure criterion:** Test environment setup scripts and result parsing scripts run cleanly without errors or failures.
2. **Data safety:** User worlds and configurations in `run/` remain untouched.
3. **Statistical rigor:** Any performance gain claims are based on at least 1200 ticks of measurement after 1200 ticks of JIT warmup, with mandatory comparison of P95 and P99 percentiles.
4. **Game Logic Invariant:** No vanilla despawn, lead, or name-tag mechanic is broken by enabling the mod.